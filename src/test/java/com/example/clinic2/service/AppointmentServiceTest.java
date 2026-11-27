package com.example.clinic2.service;

import com.example.clinic2.config.AppSchedulingProperties;
import com.example.clinic2.dto.appointmentdto.AppointmentCreateDto;
import com.example.clinic2.dto.appointmentdto.AppointmentResponseDto;
import com.example.clinic2.dto.appointmentdto.AppointmentUpdateDto;
import com.example.clinic2.entity.*;
import com.example.clinic2.exception.BadRequestException;
import com.example.clinic2.exception.ConflictException;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.DoctorRepository;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    @Mock
    private AppointmentRepository appointmentRepository;
    @Mock
    private DoctorRepository doctorRepository;
    @Mock
    private PatientRepository patientRepository;
    @Mock
    private UserRepository userRepository;

    private AppointmentService appointmentService;

    private Doctor doctor;
    private Patient patient;
    private User patientUser;
    private User doctorUser;
    private Authentication patientAuth;
    private Authentication doctorAuth;
    private Authentication adminAuth;

    @BeforeEach
    void setUp() {
        AppSchedulingProperties props = new AppSchedulingProperties();
        props.setSlotMinutes(30);
        props.setStartTime(LocalTime.of(9, 0));
        props.setEndTime(LocalTime.of(17, 0));
        props.setMaxDaysAhead(90);

        appointmentService = new AppointmentService(
                appointmentRepository, doctorRepository, patientRepository, userRepository, props);

        doctor = new Doctor();
        doctor.setId(1L);
        doctor.setName("Dr. Kamal");
        doctor.setSpecialization("Cardiology");

        patient = new Patient();
        patient.setId(10L);
        patient.setName("John Doe");
        patient.setAge(30);
        patient.setPhone("+94771234567");

        patientUser = new User();
        patientUser.setUsername("john");
        patientUser.setRole(Role.PATIENT);
        patientUser.setPatient(patient);

        doctorUser = new User();
        doctorUser.setUsername("kamal");
        doctorUser.setRole(Role.DOCTOR);
        doctorUser.setDoctor(doctor);

        patientAuth = new TestingAuthenticationToken("john", null, "ROLE_PATIENT");
        doctorAuth = new TestingAuthenticationToken("kamal", null, "ROLE_DOCTOR");
        adminAuth = new TestingAuthenticationToken("admin", null, "ROLE_ADMIN");
    }

    @Test
    void createAppointment_asPatient_derivesSelfAndSucceeds() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        AppointmentCreateDto dto = new AppointmentCreateDto(1L, null, tomorrow, LocalTime.of(10, 0), "Checkup");

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(patientUser));
        when(appointmentRepository.existsByDoctorIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
                1L, tomorrow, LocalTime.of(10, 0), AppointmentStatus.BOOKED)).thenReturn(false);
        when(appointmentRepository.existsByPatientIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
                10L, tomorrow, LocalTime.of(10, 0), AppointmentStatus.BOOKED)).thenReturn(false);
        when(appointmentRepository.saveAndFlush(any(Appointment.class))).thenAnswer(inv -> {
            Appointment saved = inv.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        AppointmentResponseDto result = appointmentService.createAppointment(dto, patientAuth);

        assertEquals(100L, result.getId());
        assertEquals(10L, result.getPatientId());
        assertEquals(AppointmentStatus.BOOKED, result.getAppointmentStatus());
    }

    @Test
    void createAppointment_asPatientForOtherPatient_throwsAccessDenied() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        AppointmentCreateDto dto = new AppointmentCreateDto(1L, 999L, tomorrow, LocalTime.of(10, 0), "Checkup");

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(patientUser));

        assertThrows(AccessDeniedException.class, () -> appointmentService.createAppointment(dto, patientAuth));
    }

    @Test
    void createAppointment_inPast_throwsBadRequest() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        AppointmentCreateDto dto = new AppointmentCreateDto(1L, 10L, yesterday, LocalTime.of(10, 0), "Checkup");

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
        when(patientRepository.findById(10L)).thenReturn(Optional.of(patient));

        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(dto, adminAuth));
    }

    @Test
    void createAppointment_outsideWorkingHours_throwsBadRequest() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        AppointmentCreateDto dto = new AppointmentCreateDto(1L, 10L, tomorrow, LocalTime.of(18, 0), "Checkup");

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
        when(patientRepository.findById(10L)).thenReturn(Optional.of(patient));

        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(dto, adminAuth));
    }

    @Test
    void createAppointment_misalignedSlot_throwsBadRequest() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        AppointmentCreateDto dto = new AppointmentCreateDto(1L, 10L, tomorrow, LocalTime.of(10, 15), "Checkup");

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
        when(patientRepository.findById(10L)).thenReturn(Optional.of(patient));

        assertThrows(BadRequestException.class, () -> appointmentService.createAppointment(dto, adminAuth));
    }

    @Test
    void createAppointment_doctorDoubleBooking_throwsConflict() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        AppointmentCreateDto dto = new AppointmentCreateDto(1L, 10L, tomorrow, LocalTime.of(10, 0), "Checkup");

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
        when(patientRepository.findById(10L)).thenReturn(Optional.of(patient));
        when(appointmentRepository.existsByDoctorIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
                1L, tomorrow, LocalTime.of(10, 0), AppointmentStatus.BOOKED)).thenReturn(true);

        assertThrows(ConflictException.class, () -> appointmentService.createAppointment(dto, adminAuth));
    }

    @Test
    void createAppointment_patientDoubleBooking_throwsConflict() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        AppointmentCreateDto dto = new AppointmentCreateDto(1L, 10L, tomorrow, LocalTime.of(10, 0), "Checkup");

        when(doctorRepository.findById(1L)).thenReturn(Optional.of(doctor));
        when(patientRepository.findById(10L)).thenReturn(Optional.of(patient));
        when(appointmentRepository.existsByDoctorIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
                1L, tomorrow, LocalTime.of(10, 0), AppointmentStatus.BOOKED)).thenReturn(false);
        when(appointmentRepository.existsByPatientIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
                10L, tomorrow, LocalTime.of(10, 0), AppointmentStatus.BOOKED)).thenReturn(true);

        assertThrows(ConflictException.class, () -> appointmentService.createAppointment(dto, adminAuth));
    }

    @Test
    void updateAppointmentStatus_completedBeforeDate_throwsConflict() {
        Appointment ap = new Appointment();
        ap.setId(50L);
        ap.setDoctor(doctor);
        ap.setPatient(patient);
        ap.setAppointmentDate(LocalDate.now().plusDays(2));
        ap.setStartTime(LocalTime.of(10, 0));
        ap.setAppointmentStatus(AppointmentStatus.BOOKED);

        when(appointmentRepository.findById(50L)).thenReturn(Optional.of(ap));
        when(userRepository.findByUsername("kamal")).thenReturn(Optional.of(doctorUser));

        assertThrows(ConflictException.class,
                () -> appointmentService.updateAppointmentStatus(50L, AppointmentStatus.COMPLETED, doctorAuth));
    }

    @Test
    void updateAppointmentStatus_fromCancelled_throwsConflict() {
        Appointment ap = new Appointment();
        ap.setId(50L);
        ap.setDoctor(doctor);
        ap.setPatient(patient);
        ap.setAppointmentDate(LocalDate.now());
        ap.setStartTime(LocalTime.of(10, 0));
        ap.setAppointmentStatus(AppointmentStatus.CANCELLED);

        when(appointmentRepository.findById(50L)).thenReturn(Optional.of(ap));
        when(userRepository.findByUsername("kamal")).thenReturn(Optional.of(doctorUser));

        assertThrows(ConflictException.class,
                () -> appointmentService.updateAppointmentStatus(50L, AppointmentStatus.COMPLETED, doctorAuth));
    }

    @Test
    void rescheduleAppointment_whenCancelled_throwsConflict() {
        Appointment ap = new Appointment();
        ap.setId(50L);
        ap.setDoctor(doctor);
        ap.setPatient(patient);
        ap.setAppointmentDate(LocalDate.now().plusDays(1));
        ap.setStartTime(LocalTime.of(10, 0));
        ap.setAppointmentStatus(AppointmentStatus.CANCELLED);

        when(appointmentRepository.findById(50L)).thenReturn(Optional.of(ap));

        AppointmentUpdateDto dto = new AppointmentUpdateDto(LocalDate.now().plusDays(2), LocalTime.of(11, 0));
        assertThrows(ConflictException.class,
                () -> appointmentService.rescheduleAppointment(50L, dto, adminAuth));
    }
}
