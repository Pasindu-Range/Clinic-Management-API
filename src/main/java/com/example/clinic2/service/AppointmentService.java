package com.example.clinic2.service;

import com.example.clinic2.config.AppSchedulingProperties;
import com.example.clinic2.dto.appointmentdto.AppointmentCreateDto;
import com.example.clinic2.dto.appointmentdto.AppointmentResponseDto;
import com.example.clinic2.dto.appointmentdto.AppointmentUpdateDto;
import com.example.clinic2.entity.*;
import com.example.clinic2.exception.AppointmentNotFoundException;
import com.example.clinic2.exception.BadRequestException;
import com.example.clinic2.exception.ConflictException;
import com.example.clinic2.exception.DoctorNotFoundException;
import com.example.clinic2.exception.PatientNotFoundException;
import com.example.clinic2.mapper.AppointmentMapper;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.DoctorRepository;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import com.example.clinic2.security.SecurityUtils;
import jakarta.persistence.criteria.Predicate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class AppointmentService {

    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("id", "appointmentDate", "startTime", "appointmentStatus");

    private final AppointmentRepository appointmentRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final AppSchedulingProperties schedulingProperties;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              DoctorRepository doctorRepository,
                              PatientRepository patientRepository,
                              UserRepository userRepository,
                              AppSchedulingProperties schedulingProperties) {
        this.appointmentRepository = appointmentRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.userRepository = userRepository;
        this.schedulingProperties = schedulingProperties;
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponseDto> getAllAppointments(Pageable pageable, Authentication authentication) {
        SortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        if (SecurityUtils.hasRole(authentication, "ADMIN")) {
            return appointmentRepository.findAll(pageable).map(AppointmentMapper::toDto);
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor doctor = getAuthenticatedDoctor(authentication);
            return appointmentRepository.findByDoctorId(doctor.getId(), pageable).map(AppointmentMapper::toDto);
        }
        throw new AccessDeniedException("Access denied");
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponseDto> searchAppointments(
            Long doctorId,
            Long patientId,
            AppointmentStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable,
            Authentication authentication) {

        SortValidator.validate(pageable, ALLOWED_SORT_FIELDS);

        Long effectiveDoctorId = doctorId;
        Long effectivePatientId = patientId;

        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor doctor = getAuthenticatedDoctor(authentication);
            if (doctorId != null && !doctorId.equals(doctor.getId())) {
                throw new AccessDeniedException("Doctors can only search their own appointments");
            }
            effectiveDoctorId = doctor.getId();
        } else if (SecurityUtils.hasRole(authentication, "PATIENT")) {
            Patient patient = getAuthenticatedPatient(authentication);
            if (patientId != null && !patientId.equals(patient.getId())) {
                throw new AccessDeniedException("Patients can only search their own appointments");
            }
            effectivePatientId = patient.getId();
        } else if (!SecurityUtils.hasRole(authentication, "ADMIN")) {
            throw new AccessDeniedException("Access denied");
        }

        final Long finalDoctorId = effectiveDoctorId;
        final Long finalPatientId = effectivePatientId;

        Specification<Appointment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (finalDoctorId != null) {
                predicates.add(cb.equal(root.get("doctor").get("id"), finalDoctorId));
            }
            if (finalPatientId != null) {
                predicates.add(cb.equal(root.get("patient").get("id"), finalPatientId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("appointmentStatus"), status));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("appointmentDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("appointmentDate"), toDate));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return appointmentRepository.findAll(spec, pageable).map(AppointmentMapper::toDto);
    }

    @Transactional(readOnly = true)
    public AppointmentResponseDto getAppointmentById(Long id, Authentication authentication) {
        Appointment appointment = findAppointmentOrThrow(id);
        enforceAppointmentAccess(appointment, authentication);
        return AppointmentMapper.toDto(appointment);
    }

    @Transactional
    public AppointmentResponseDto createAppointment(AppointmentCreateDto dto, Authentication authentication) {
        Doctor existedDoctor = doctorRepository.findById(dto.getDoctorId())
                .orElseThrow(() -> new DoctorNotFoundException("Doctor not found with id: " + dto.getDoctorId()));

        Patient existedPatient;
        if (SecurityUtils.hasRole(authentication, "ADMIN")) {
            if (dto.getPatientId() == null) {
                throw new BadRequestException("patientId is required when booking as ADMIN");
            }
            existedPatient = patientRepository.findById(dto.getPatientId())
                    .orElseThrow(() -> new PatientNotFoundException("Patient not found with id: " + dto.getPatientId()));
        } else if (SecurityUtils.hasRole(authentication, "PATIENT")) {
            existedPatient = getAuthenticatedPatient(authentication);
            if (dto.getPatientId() != null && !dto.getPatientId().equals(existedPatient.getId())) {
                throw new AccessDeniedException("Patients can only book appointments for themselves");
            }
        } else {
            throw new AccessDeniedException("Access denied");
        }

        validateSlot(dto.getDate(), dto.getTime());

        if (appointmentRepository.existsByDoctorIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
                existedDoctor.getId(), dto.getDate(), dto.getTime(), AppointmentStatus.BOOKED)) {
            throw new ConflictException("Doctor already has a booked appointment in this time slot");
        }
        if (appointmentRepository.existsByPatientIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
                existedPatient.getId(), dto.getDate(), dto.getTime(), AppointmentStatus.BOOKED)) {
            throw new ConflictException("Patient already has a booked appointment at this date and time");
        }

        Appointment newAppointment = AppointmentMapper.toEntity(existedPatient, existedDoctor, dto);
        try {
            Appointment savedAppointment = appointmentRepository.saveAndFlush(newAppointment);
            return AppointmentMapper.toDto(savedAppointment);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Doctor already has a booked appointment in this time slot");
        }
    }

    @Transactional
    public void rescheduleAppointment(Long appointmentId, AppointmentUpdateDto dto, Authentication authentication) {
        Appointment appointment = findAppointmentOrThrow(appointmentId);
        enforceAppointmentAccess(appointment, authentication);

        if (appointment.getAppointmentStatus() != AppointmentStatus.BOOKED) {
            throw new ConflictException("Only BOOKED appointments can be rescheduled (current status: "
                    + appointment.getAppointmentStatus() + ")");
        }

        validateSlot(dto.getDate(), dto.getTime());

        if (appointmentRepository.existsByDoctorIdAndAppointmentDateAndStartTimeAndAppointmentStatusAndIdNot(
                appointment.getDoctor().getId(), dto.getDate(), dto.getTime(), AppointmentStatus.BOOKED, appointmentId)) {
            throw new ConflictException("Doctor already has a booked appointment in this time slot");
        }
        if (appointmentRepository.existsByPatientIdAndAppointmentDateAndStartTimeAndAppointmentStatusAndIdNot(
                appointment.getPatient().getId(), dto.getDate(), dto.getTime(), AppointmentStatus.BOOKED, appointmentId)) {
            throw new ConflictException("Patient already has a booked appointment at this date and time");
        }

        AppointmentMapper.rescheduleAppointment(appointment, dto);
        try {
            appointmentRepository.saveAndFlush(appointment);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Doctor already has a booked appointment in this time slot");
        }
    }

    @Transactional
    public void updateAppointmentStatus(
            Long appointmentId,
            AppointmentStatus status,
            Authentication authentication) {

        Appointment appointment = findAppointmentOrThrow(appointmentId);
        enforceAppointmentAccess(appointment, authentication);

        if (SecurityUtils.hasRole(authentication, "PATIENT") && status != AppointmentStatus.CANCELLED) {
            throw new AccessDeniedException("Patients can only cancel their own appointments");
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")
                && status != AppointmentStatus.CANCELLED
                && status != AppointmentStatus.COMPLETED) {
            throw new AccessDeniedException("Doctors can only mark appointments as CANCELLED or COMPLETED");
        }

        AppointmentStatus current = appointment.getAppointmentStatus();
        if (current != AppointmentStatus.BOOKED) {
            throw new ConflictException("Cannot transition appointment from " + current + " to " + status);
        }
        if (status == AppointmentStatus.BOOKED) {
            throw new ConflictException("Appointment is already BOOKED");
        }
        if (status == AppointmentStatus.COMPLETED && appointment.getAppointmentDate().isAfter(LocalDate.now())) {
            throw new ConflictException("Cannot mark appointment as COMPLETED before the appointment date");
        }

        appointment.setAppointmentStatus(status);
        appointmentRepository.save(appointment);
    }

    @Transactional
    public void deleteAppointment(Long appointmentId) {
        Appointment appointment = findAppointmentOrThrow(appointmentId);
        appointmentRepository.delete(appointment);
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponseDto> getMyAppointments(Authentication authentication) {
        if (SecurityUtils.hasRole(authentication, "PATIENT")) {
            Patient patient = getAuthenticatedPatient(authentication);
            return appointmentRepository.findByPatientId(patient.getId()).stream()
                    .map(AppointmentMapper::toDto)
                    .toList();
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor doctor = getAuthenticatedDoctor(authentication);
            return appointmentRepository.findByDoctorId(doctor.getId()).stream()
                    .map(AppointmentMapper::toDto)
                    .toList();
        }
        throw new AccessDeniedException("Access denied");
    }

    private void validateSlot(LocalDate date, LocalTime time) {
        LocalDate today = LocalDate.now();
        if (date.isBefore(today)) {
            throw new BadRequestException("Cannot book or reschedule an appointment in the past");
        }
        if (date.equals(today) && !time.isAfter(LocalTime.now())) {
            throw new BadRequestException("Cannot book or reschedule an appointment in the past");
        }
        if (date.isAfter(today.plusDays(schedulingProperties.getMaxDaysAhead()))) {
            throw new BadRequestException("Cannot book more than "
                    + schedulingProperties.getMaxDaysAhead() + " days in advance");
        }

        LocalTime workStart = schedulingProperties.getStartTime();
        LocalTime workEnd = schedulingProperties.getEndTime();
        int slotMinutes = schedulingProperties.getSlotMinutes();

        if (time.isBefore(workStart) || time.plusMinutes(slotMinutes).isAfter(workEnd)) {
            throw new BadRequestException("Appointment time must be within working hours ("
                    + workStart + " - " + workEnd + ")");
        }

        long minutesFromStart = Duration.between(workStart, time).toMinutes();
        if (time.getSecond() != 0 || time.getNano() != 0 || minutesFromStart % slotMinutes != 0) {
            throw new BadRequestException("Appointment time must align to " + slotMinutes + "-minute slot boundaries");
        }
    }

    private Appointment findAppointmentOrThrow(Long id) {
        return appointmentRepository.findById(id)
                .orElseThrow(() -> new AppointmentNotFoundException("Appointment not found with id: " + id));
    }

    private void enforceAppointmentAccess(Appointment appointment, Authentication authentication) {
        if (SecurityUtils.hasRole(authentication, "ADMIN")) {
            return;
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor doctor = getAuthenticatedDoctor(authentication);
            if (!appointment.getDoctor().getId().equals(doctor.getId())) {
                throw new AccessDeniedException("You can only access your own appointments");
            }
            return;
        }
        if (SecurityUtils.hasRole(authentication, "PATIENT")) {
            Patient patient = getAuthenticatedPatient(authentication);
            if (!appointment.getPatient().getId().equals(patient.getId())) {
                throw new AccessDeniedException("You can only access your own appointments");
            }
            return;
        }
        throw new AccessDeniedException("Access denied");
    }

    private Patient getAuthenticatedPatient(Authentication authentication) {
        String username = SecurityUtils.getNormalizedUsername(authentication);
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new PatientNotFoundException("Patient profile not found"));
        if (user.getPatient() == null) {
            throw new PatientNotFoundException("Patient profile not found");
        }
        return user.getPatient();
    }

    private Doctor getAuthenticatedDoctor(Authentication authentication) {
        String username = SecurityUtils.getNormalizedUsername(authentication);
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new DoctorNotFoundException("Doctor profile not found"));
        if (user.getDoctor() == null) {
            throw new DoctorNotFoundException("Doctor profile not found");
        }
        return user.getDoctor();
    }
}
