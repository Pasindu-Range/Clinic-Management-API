package com.example.clinic2.service;

import com.example.clinic2.dto.patientDto.PatientResponseDto;
import com.example.clinic2.entity.*;
import com.example.clinic2.exception.ConflictException;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PatientServiceTest {

    @Mock
    private PatientRepository patientRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AppointmentRepository appointmentRepository;

    private PatientService patientService;

    @BeforeEach
    void setUp() {
        patientService = new PatientService(patientRepository, userRepository, appointmentRepository);
    }

    @Test
    void deletePatient_withAppointments_throwsConflict() {
        when(patientRepository.existsById(1L)).thenReturn(true);
        when(appointmentRepository.findByPatientId(1L)).thenReturn(List.of(new Appointment()));

        assertThrows(ConflictException.class, () -> patientService.deletePatient(1L));
    }

    @Test
    void deletePatient_withoutAppointments_deletesUserAndPatient() {
        User user = new User();
        when(patientRepository.existsById(1L)).thenReturn(true);
        when(appointmentRepository.findByPatientId(1L)).thenReturn(List.of());
        when(userRepository.findByPatientId(1L)).thenReturn(Optional.of(user));

        patientService.deletePatient(1L);

        verify(userRepository).delete(user);
        verify(patientRepository).deleteById(1L);
    }

    @Test
    void getById_patientAccessingOther_throwsAccessDenied() {
        Patient target = new Patient(2L, "Other", 25, "+94771111111", null);
        Patient self = new Patient(1L, "Self", 30, "+94772222222", null);
        User selfUser = new User(10L, "self", "pw", Role.PATIENT, self, null);

        when(patientRepository.findById(2L)).thenReturn(Optional.of(target));
        when(userRepository.findByUsername("self")).thenReturn(Optional.of(selfUser));

        TestingAuthenticationToken auth = new TestingAuthenticationToken("self", null, "ROLE_PATIENT");
        assertThrows(AccessDeniedException.class, () -> patientService.getById(2L, auth));
    }

    @Test
    void getById_doctorWithAppointment_succeeds() {
        Patient target = new Patient(2L, "Jane", 25, "+94771111111", null);
        Doctor doc = new Doctor(5L, "Dr. A", "GP", null);
        User docUser = new User(11L, "dra", "pw", Role.DOCTOR, null, doc);

        when(patientRepository.findById(2L)).thenReturn(Optional.of(target));
        when(userRepository.findByUsername("dra")).thenReturn(Optional.of(docUser));
        when(appointmentRepository.existsByDoctorIdAndPatientId(5L, 2L)).thenReturn(true);

        TestingAuthenticationToken auth = new TestingAuthenticationToken("dra", null, "ROLE_DOCTOR");
        PatientResponseDto dto = patientService.getById(2L, auth);
        assertEquals(2L, dto.getId());
    }
}
