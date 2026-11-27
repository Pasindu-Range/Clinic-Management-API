package com.example.clinic2.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Table(
        name = "appointment",
        indexes = {
                @Index(name = "idx_appointment_doctor_date_time", columnList = "doctor_id, appointment_date, start_time"),
                @Index(name = "idx_appointment_patient", columnList = "patient_id")
        }
)
public class Appointment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "appointment_date", nullable = false)
    private LocalDate appointmentDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "appointment_status", nullable = false)
    private AppointmentStatus appointmentStatus;

    @Column(name = "active_slot_key", unique = true, length = 100)
    private String activeSlotKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @PrePersist
    @PreUpdate
    private void syncActiveSlotKey() {
        if (appointmentStatus == AppointmentStatus.BOOKED
                && doctor != null && doctor.getId() != null
                && appointmentDate != null && startTime != null) {
            this.activeSlotKey = doctor.getId() + "_" + appointmentDate + "_" + startTime;
        } else {
            this.activeSlotKey = null;
        }
    }
}
