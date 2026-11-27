package com.example.clinic2.service;

import com.example.clinic2.config.AppSchedulingProperties;
import com.example.clinic2.dto.appointmentdto.AppointmentResponseDto;
import com.example.clinic2.dto.doctorDto.DoctorAvailabilityDto;
import com.example.clinic2.dto.doctorDto.DoctorCreateDto;
import com.example.clinic2.dto.doctorDto.DoctorDetailsDto;
import com.example.clinic2.dto.doctorDto.DoctorResponseDto;
import com.example.clinic2.dto.doctorDto.DoctorUpdateDto;
import com.example.clinic2.dto.patientDto.PatientResponseDto;
import com.example.clinic2.entity.Appointment;
import com.example.clinic2.entity.AppointmentStatus;
import com.example.clinic2.entity.Doctor;
import com.example.clinic2.entity.Patient;
import com.example.clinic2.entity.Role;
import com.example.clinic2.entity.User;
import com.example.clinic2.exception.BadRequestException;
import com.example.clinic2.exception.ConflictException;
import com.example.clinic2.exception.DoctorNotFoundException;
import com.example.clinic2.mapper.AppointmentMapper;
import com.example.clinic2.mapper.DoctorMapper;
import com.example.clinic2.mapper.PatientMapper;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.DoctorRepository;
import com.example.clinic2.repo.UserRepository;
import com.example.clinic2.security.SecurityUtils;
import jakarta.persistence.criteria.Predicate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DoctorService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "name", "specialization");
    private static final Set<String> ALLOWED_APPOINTMENT_SORT_FIELDS =
            Set.of("id", "appointmentDate", "startTime", "appointmentStatus");

    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppSchedulingProperties schedulingProperties;

    public DoctorService(DoctorRepository doctorRepository,
                         AppointmentRepository appointmentRepository,
                         UserRepository userRepository,
                         PasswordEncoder passwordEncoder,
                         AppSchedulingProperties schedulingProperties) {
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.schedulingProperties = schedulingProperties;
    }

    @Transactional(readOnly = true)
    public Page<DoctorResponseDto> getAllDoctors(Pageable pageable) {
        SortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        return doctorRepository.findAll(pageable).map(DoctorMapper::toDto);
    }

    @Transactional(readOnly = true)
    public DoctorResponseDto getDoctorById(Long id) {
        Doctor doctor = findDoctorOrThrow(id);
        return DoctorMapper.toDto(doctor);
    }

    @Transactional(readOnly = true)
    public DoctorResponseDto getMyProfile(Authentication authentication) {
        Doctor doctor = getAuthenticatedDoctor(authentication);
        return DoctorMapper.toDto(doctor);
    }

    @Transactional(readOnly = true)
    public Page<AppointmentResponseDto> getMyAppointments(Pageable pageable, Authentication authentication) {
        SortValidator.validate(pageable, ALLOWED_APPOINTMENT_SORT_FIELDS);
        Doctor doctor = getAuthenticatedDoctor(authentication);
        return appointmentRepository.findByDoctorId(doctor.getId(), pageable).map(AppointmentMapper::toDto);
    }

    @Transactional
    public DoctorResponseDto createDoctor(DoctorCreateDto dto) {
        String normalizedUsername = dto.getUsername().trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByUsername(normalizedUsername).isPresent()) {
            throw new ConflictException("Username already exists");
        }

        Doctor doctor = DoctorMapper.toEntity(dto);
        Doctor savedDoctor = doctorRepository.save(doctor);

        User user = new User();
        user.setUsername(normalizedUsername);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRole(Role.DOCTOR);
        user.setDoctor(savedDoctor);

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Username already exists");
        }

        return DoctorMapper.toDto(savedDoctor);
    }

    @Transactional
    public DoctorResponseDto updateDoctor(Long id, DoctorUpdateDto dto, Authentication authentication) {
        Doctor existedDoctor = findDoctorOrThrow(id);
        enforceAdminOrOwnDoctor(id, authentication);

        DoctorMapper.updateEntity(existedDoctor, dto);
        Doctor updatedDoctor = doctorRepository.save(existedDoctor);
        return DoctorMapper.toDto(updatedDoctor);
    }

    @Transactional
    public void deleteDoctor(Long id) {
        if (!doctorRepository.existsById(id)) {
            throw new DoctorNotFoundException("Doctor not found with id: " + id);
        }
        if (!appointmentRepository.findByDoctorId(id).isEmpty()) {
            throw new ConflictException("Cannot delete doctor with existing appointments");
        }
        userRepository.findByDoctorId(id).ifPresent(userRepository::delete);
        doctorRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public Page<DoctorResponseDto> searchDoctors(
            String name,
            String specialization,
            Pageable pageable) {

        SortValidator.validate(pageable, ALLOWED_SORT_FIELDS);

        Specification<Doctor> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (name != null && !name.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("name")), "%" + name.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (specialization != null && !specialization.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("specialization")),
                        "%" + specialization.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return doctorRepository.findAll(spec, pageable).map(DoctorMapper::toDto);
    }

    @Transactional(readOnly = true)
    public DoctorDetailsDto getDoctorDetails(Long doctorId, Authentication authentication) {
        Doctor doctor = findDoctorOrThrow(doctorId);
        enforceAdminOrOwnDoctor(doctorId, authentication);

        List<Patient> patients = appointmentRepository.findPatientsByDoctorId(doctorId);
        List<PatientResponseDto> patientDtos = PatientMapper.toDtoList(patients);

        return DoctorMapper.toDetailsDto(doctor, patientDtos);
    }

    @Transactional(readOnly = true)
    public DoctorAvailabilityDto getDoctorAvailability(Long doctorId, LocalDate date) {
        findDoctorOrThrow(doctorId);

        LocalDate today = LocalDate.now();
        if (date.isBefore(today)) {
            throw new BadRequestException("Date cannot be in the past");
        }
        if (date.isAfter(today.plusDays(schedulingProperties.getMaxDaysAhead()))) {
            throw new BadRequestException("Date exceeds maximum booking horizon of "
                    + schedulingProperties.getMaxDaysAhead() + " days");
        }

        Set<LocalTime> bookedTimes = appointmentRepository
                .findByDoctorIdAndAppointmentDateAndAppointmentStatus(doctorId, date, AppointmentStatus.BOOKED)
                .stream()
                .map(Appointment::getStartTime)
                .collect(Collectors.toSet());

        int slotMinutes = schedulingProperties.getSlotMinutes();
        LocalTime cursor = schedulingProperties.getStartTime();
        LocalTime end = schedulingProperties.getEndTime();
        LocalTime nowTime = LocalTime.now();

        List<LocalTime> availableSlots = new ArrayList<>();
        while (!cursor.plusMinutes(slotMinutes).isAfter(end)) {
            boolean inPastToday = date.equals(today) && !cursor.isAfter(nowTime);
            if (!inPastToday && !bookedTimes.contains(cursor)) {
                availableSlots.add(cursor);
            }
            cursor = cursor.plusMinutes(slotMinutes);
        }

        return new DoctorAvailabilityDto(doctorId, date, slotMinutes, availableSlots);
    }

    private Doctor findDoctorOrThrow(Long id) {
        return doctorRepository.findById(id)
                .orElseThrow(() -> new DoctorNotFoundException("Doctor not found with id: " + id));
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

    private void enforceAdminOrOwnDoctor(Long doctorId, Authentication authentication) {
        if (SecurityUtils.hasRole(authentication, "ADMIN")) {
            return;
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor ownDoctor = getAuthenticatedDoctor(authentication);
            if (!ownDoctor.getId().equals(doctorId)) {
                throw new AccessDeniedException("You can only access your own doctor record");
            }
            return;
        }
        throw new AccessDeniedException("Access denied");
    }
}
