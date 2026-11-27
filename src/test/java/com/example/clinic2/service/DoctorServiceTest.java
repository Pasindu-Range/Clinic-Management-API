package com.example.clinic2.service;

import com.example.clinic2.config.AppSchedulingProperties;
import com.example.clinic2.dto.doctorDto.DoctorAvailabilityDto;
import com.example.clinic2.dto.doctorDto.DoctorCreateDto;
import com.example.clinic2.dto.doctorDto.DoctorResponseDto;
import com.example.clinic2.dto.doctorDto.DoctorUpdateDto;
import com.example.clinic2.entity.*;
import com.example.clinic2.exception.ConflictException;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.DoctorRepository;
import com.example.clinic2.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorServiceTest {

    @Mock
    private DoctorRepository doctorRepository;
    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    private DoctorService doctorService;

    @BeforeEach
    void setUp() {
        AppSchedulingProperties props = new AppSchedulingProperties();
        props.setSlotMinutes(30);
        props.setStartTime(LocalTime.of(9, 0));
        props.setEndTime(LocalTime.of(11, 0));
        props.setMaxDaysAhead(90);

        doctorService = new DoctorService(
                doctorRepository, appointmentRepository, userRepository, passwordEncoder, props);
    }

    @Test
    void createDoctor_createsDoctorAndNormalizedUser() {
        DoctorCreateDto dto = new DoctorCreateDto("Dr. Kamal", "Cardiology", " Dr.Kamal ", "Password123!");
        when(userRepository.findByUsername("dr.kamal")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Password123!")).thenReturn("encoded");
        when(doctorRepository.save(any(Doctor.class))).thenAnswer(inv -> {
            Doctor d = inv.getArgument(0);
            d.setId(1L);
            return d;
        });

        DoctorResponseDto response = doctorService.createDoctor(dto);

        assertEquals(1L, response.getId());
        assertEquals("Dr. Kamal", response.getName());
        verify(userRepository).saveAndFlush(argThat(u ->
                u.getUsername().equals("dr.kamal") && u.getRole() == Role.DOCTOR));
    }

    @Test
    void createDoctor_duplicateUsername_throwsConflict() {
        DoctorCreateDto dto = new DoctorCreateDto("Dr. Kamal", "Cardiology", "dr.kamal", "Password123!");
        when(userRepository.findByUsername("dr.kamal")).thenReturn(Optional.of(new User()));

        assertThrows(ConflictException.class, () -> doctorService.createDoctor(dto));
    }

    @Test
    void deleteDoctor_withAppointments_throwsConflict() {
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(appointmentRepository.findByDoctorId(1L)).thenReturn(List.of(new Appointment()));

        assertThrows(ConflictException.class, () -> doctorService.deleteDoctor(1L));
    }

    @Test
    void deleteDoctor_withoutAppointments_deletesUserAndDoctor() {
        User user = new User();
        when(doctorRepository.existsById(1L)).thenReturn(true);
        when(appointmentRepository.findByDoctorId(1L)).thenReturn(List.of());
        when(userRepository.findByDoctorId(1L)).thenReturn(Optional.of(user));

        doctorService.deleteDoctor(1L);

        verify(userRepository).delete(user);
        verify(doctorRepository).deleteById(1L);
    }

    @Test
    void updateDoctor_otherDoctor_throwsAccessDenied() {
        Doctor target = new Doctor(2L, "Dr. Other", "Neuro", null);
        Doctor own = new Doctor(1L, "Dr. Own", "Cardio", null);
        User ownUser = new User(10L, "dr.own", "pw", Role.DOCTOR, null, own);

        when(doctorRepository.findById(2L)).thenReturn(Optional.of(target));
        when(userRepository.findByUsername("dr.own")).thenReturn(Optional.of(ownUser));

        TestingAuthenticationToken auth = new TestingAuthenticationToken("dr.own", null, "ROLE_DOCTOR");
        assertThrows(AccessDeniedException.class,
                () -> doctorService.updateDoctor(2L, new DoctorUpdateDto("X", "Y"), auth));
    }

    @Test
    void getDoctorAvailability_excludesBookedSlots() {
        Doctor doc = new Doctor(1L, "Dr. Kamal", "Cardio", null);
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        Appointment booked = new Appointment();
        booked.setStartTime(LocalTime.of(9, 30));

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doc));
        when(appointmentRepository.findByDoctorIdAndAppointmentDateAndAppointmentStatus(
                1L, tomorrow, AppointmentStatus.BOOKED)).thenReturn(List.of(booked));

        DoctorAvailabilityDto availability = doctorService.getDoctorAvailability(1L, tomorrow);

        assertEquals(List.of(LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(10, 30)),
                availability.getAvailableSlots());
    }
}
