package com.example.clinic2.dto.appointmentdto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class AppointmentCreateDto {
    @NotNull(message = "Doctor ID is required.")
    private Long doctorId;

    private Long patientId;

    @NotNull(message = "Date is required.")
    @FutureOrPresent(message = "Appointment date must be today or in the future.")
    private LocalDate date;

    @NotNull(message = "Time is required.")
    private LocalTime time;

    @Size(max = 500, message = "Reason must be at most 500 characters.")
    private String reason;
}
