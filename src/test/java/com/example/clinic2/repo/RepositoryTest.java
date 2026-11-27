package com.example.clinic2.repo;

import com.example.clinic2.entity.*;
import jakarta.persistence.criteria.Predicate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
class RepositoryTest {

    @Autowired
    private DoctorRepository doctorRepository;

    @Autowired
    private PatientRepository patientRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Test
    void doctorSpecification_combinesNameAndSpecialization() {
        doctorRepository.save(new Doctor(null, "Dr. Kamal Perera", "Cardiology", null));
        doctorRepository.save(new Doctor(null, "Dr. Kamal Silva", "Dermatology", null));

        Specification<Doctor> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.like(cb.lower(root.get("name")), "%kamal%"));
            predicates.add(cb.like(cb.lower(root.get("specialization")), "%cardio%"));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Doctor> result = doctorRepository.findAll(spec, PageRequest.of(0, 10));
        assertEquals(1, result.getTotalElements());
        assertEquals("Dr. Kamal Perera", result.getContent().get(0).getName());
    }

    @Test
    void activeSlotKey_preventsDuplicateBookedSlotAtDbLevel() {
        Doctor doc = doctorRepository.save(new Doctor(null, "Dr. A", "GP", null));
        Patient p1 = patientRepository.save(new Patient(null, "P1", 25, "0771111111", null));
        Patient p2 = patientRepository.save(new Patient(null, "P2", 30, "0772222222", null));

        LocalDate date = LocalDate.now().plusDays(1);
        LocalTime time = LocalTime.of(10, 0);

        Appointment a1 = new Appointment(null, date, time, "Visit 1", AppointmentStatus.BOOKED, null, p1, doc);
        appointmentRepository.saveAndFlush(a1);

        Appointment a2 = new Appointment(null, date, time, "Visit 2", AppointmentStatus.BOOKED, null, p2, doc);
        assertThrows(DataIntegrityViolationException.class, () -> appointmentRepository.saveAndFlush(a2));
    }
}
