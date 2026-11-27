package com.example.clinic2.dto.doctorDto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class DoctorAvailabilityDto {
    private Long doctorId;
    private LocalDate date;
    private int slotMinutes;
    private List<LocalTime> availableSlots;
}
