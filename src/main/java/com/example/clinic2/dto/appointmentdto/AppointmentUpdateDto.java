package com.example.clinic2.dto.appointmentdto;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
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
public class AppointmentUpdateDto {
    @NotNull(message = "Date is required.")
    @FutureOrPresent(message = "Appointment date must be today or in the future.")
    private LocalDate date;

    @NotNull(message = "Time is required.")
    private LocalTime time;
}
