package com.example.clinic2.service;

import com.example.clinic2.dto.patientDto.PatientCreateDto;
import com.example.clinic2.dto.patientDto.PatientResponseDto;
import com.example.clinic2.entity.Doctor;
import com.example.clinic2.entity.Patient;
import com.example.clinic2.entity.User;
import com.example.clinic2.exception.ConflictException;
import com.example.clinic2.exception.DoctorNotFoundException;
import com.example.clinic2.exception.PatientNotFoundException;
import com.example.clinic2.mapper.PatientMapper;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import com.example.clinic2.security.SecurityUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
public class PatientService {
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "name", "age");

    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final AppointmentRepository appointmentRepository;

    public PatientService(PatientRepository patientRepository,
                          UserRepository userRepository,
                          AppointmentRepository appointmentRepository) {
        this.patientRepository = patientRepository;
        this.userRepository = userRepository;
        this.appointmentRepository = appointmentRepository;
    }

    @Transactional(readOnly = true)
    public Page<PatientResponseDto> getAll(Pageable pageable, Authentication authentication) {
        SortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        if (SecurityUtils.hasRole(authentication, "ADMIN")) {
            return patientRepository.findAll(pageable).map(PatientMapper::toDto);
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor doctor = getAuthenticatedDoctor(authentication);
            return appointmentRepository.findDistinctPatientsByDoctorId(doctor.getId(), pageable)
                    .map(PatientMapper::toDto);
        }
        throw new AccessDeniedException("Access denied");
    }

    @Transactional(readOnly = true)
    public PatientResponseDto getById(Long id, Authentication authentication) {
        Patient patient = findPatientOrThrow(id);

        if (SecurityUtils.hasRole(authentication, "ADMIN")) {
            return PatientMapper.toDto(patient);
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor doctor = getAuthenticatedDoctor(authentication);
            if (!appointmentRepository.existsByDoctorIdAndPatientId(doctor.getId(), id)) {
                throw new AccessDeniedException("You can only view patients you have appointments with");
            }
            return PatientMapper.toDto(patient);
        }
        if (SecurityUtils.hasRole(authentication, "PATIENT")) {
            Patient self = getAuthenticatedPatient(authentication);
            if (!self.getId().equals(id)) {
                throw new AccessDeniedException("You can only view your own patient profile");
            }
            return PatientMapper.toDto(patient);
        }
        throw new AccessDeniedException("Access denied");
    }

    @Transactional
    public PatientResponseDto createPatient(PatientCreateDto dto) {
        Patient patient = PatientMapper.toEntity(dto);
        Patient savedPatient = patientRepository.save(patient);
        return PatientMapper.toDto(savedPatient);
    }

    @Transactional
    public PatientResponseDto updatePatient(Long id, PatientCreateDto dto, Authentication authentication) {
        Patient existedPatient = findPatientOrThrow(id);

        if (!SecurityUtils.hasRole(authentication, "ADMIN")) {
            if (SecurityUtils.hasRole(authentication, "PATIENT")) {
                Patient self = getAuthenticatedPatient(authentication);
                if (!self.getId().equals(id)) {
                    throw new AccessDeniedException("You can only update your own patient profile");
                }
            } else {
                throw new AccessDeniedException("Access denied");
            }
        }

        PatientMapper.updateEntity(existedPatient, dto);
        Patient updatedPatient = patientRepository.save(existedPatient);
        return PatientMapper.toDto(updatedPatient);
    }

    @Transactional
    public void deletePatient(Long id) {
        if (!patientRepository.existsById(id)) {
            throw new PatientNotFoundException("Patient not found with id: " + id);
        }
        if (!appointmentRepository.findByPatientId(id).isEmpty()) {
            throw new ConflictException("Cannot delete patient with existing appointments");
        }
        userRepository.findByPatientId(id).ifPresent(userRepository::delete);
        patientRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public Page<PatientResponseDto> searchPatients(
            String name,
            Pageable pageable,
            Authentication authentication) {

        SortValidator.validate(pageable, ALLOWED_SORT_FIELDS);
        if (SecurityUtils.hasRole(authentication, "ADMIN")) {
            return patientRepository.findByNameContainingIgnoreCase(name, pageable)
                    .map(PatientMapper::toDto);
        }
        if (SecurityUtils.hasRole(authentication, "DOCTOR")) {
            Doctor doctor = getAuthenticatedDoctor(authentication);
            return appointmentRepository.findDistinctPatientsByDoctorIdAndName(doctor.getId(), name, pageable)
                    .map(PatientMapper::toDto);
        }
        throw new AccessDeniedException("Access denied");
    }

    @Transactional(readOnly = true)
    public PatientResponseDto getMyProfile(Authentication authentication) {
        Patient patient = getAuthenticatedPatient(authentication);
        return PatientMapper.toDto(patient);
    }

    @Transactional
    public PatientResponseDto updateMyProfile(PatientCreateDto dto, Authentication authentication) {
        Patient patient = getAuthenticatedPatient(authentication);
        PatientMapper.updateEntity(patient, dto);
        return PatientMapper.toDto(patientRepository.save(patient));
    }

    private Patient findPatientOrThrow(Long id) {
        return patientRepository.findById(id)
                .orElseThrow(() -> new PatientNotFoundException("Patient not found with id: " + id));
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
