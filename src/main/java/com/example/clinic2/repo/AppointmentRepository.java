package com.example.clinic2.repo;

import com.example.clinic2.entity.Appointment;
import com.example.clinic2.entity.AppointmentStatus;
import com.example.clinic2.entity.Patient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long>, JpaSpecificationExecutor<Appointment> {

    @Override
    @EntityGraph(attributePaths = {"doctor", "patient"})
    Page<Appointment> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"doctor", "patient"})
    Page<Appointment> findAll(Specification<Appointment> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"doctor", "patient"})
    Optional<Appointment> findById(Long id);

    @Query("""
        SELECT DISTINCT a.patient
        FROM Appointment a
        WHERE a.doctor.id = :doctorId
        """)
    List<Patient> findPatientsByDoctorId(@Param("doctorId") Long doctorId);

    @Query("""
        SELECT DISTINCT a.patient
        FROM Appointment a
        WHERE a.doctor.id = :doctorId
        """)
    Page<Patient> findDistinctPatientsByDoctorId(@Param("doctorId") Long doctorId, Pageable pageable);

    @Query("""
        SELECT DISTINCT a.patient
        FROM Appointment a
        WHERE a.doctor.id = :doctorId
          AND LOWER(a.patient.name) LIKE LOWER(CONCAT('%', :name, '%'))
        """)
    Page<Patient> findDistinctPatientsByDoctorIdAndName(
            @Param("doctorId") Long doctorId,
            @Param("name") String name,
            Pageable pageable);

    boolean existsByDoctorIdAndPatientId(Long doctorId, Long patientId);

    @EntityGraph(attributePaths = {"doctor", "patient"})
    List<Appointment> findByPatientId(Long patientId);

    @EntityGraph(attributePaths = {"doctor", "patient"})
    List<Appointment> findByDoctorId(Long doctorId);

    @EntityGraph(attributePaths = {"doctor", "patient"})
    Page<Appointment> findByDoctorId(Long doctorId, Pageable pageable);

    boolean existsByDoctorIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
            Long doctorId, LocalDate appointmentDate, LocalTime startTime, AppointmentStatus status);

    boolean existsByDoctorIdAndAppointmentDateAndStartTimeAndAppointmentStatusAndIdNot(
            Long doctorId, LocalDate appointmentDate, LocalTime startTime, AppointmentStatus status, Long id);

    boolean existsByPatientIdAndAppointmentDateAndStartTimeAndAppointmentStatus(
            Long patientId, LocalDate appointmentDate, LocalTime startTime, AppointmentStatus status);

    boolean existsByPatientIdAndAppointmentDateAndStartTimeAndAppointmentStatusAndIdNot(
            Long patientId, LocalDate appointmentDate, LocalTime startTime, AppointmentStatus status, Long id);

    List<Appointment> findByDoctorIdAndAppointmentDateAndAppointmentStatus(
            Long doctorId, LocalDate appointmentDate, AppointmentStatus status);
}
