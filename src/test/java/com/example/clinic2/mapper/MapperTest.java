package com.example.clinic2.mapper;

import com.example.clinic2.dto.appointmentdto.AppointmentCreateDto;
import com.example.clinic2.dto.appointmentdto.AppointmentResponseDto;
import com.example.clinic2.dto.appointmentdto.AppointmentUpdateDto;
import com.example.clinic2.dto.doctorDto.DoctorCreateDto;
import com.example.clinic2.dto.doctorDto.DoctorDetailsDto;
import com.example.clinic2.dto.doctorDto.DoctorResponseDto;
import com.example.clinic2.dto.doctorDto.DoctorUpdateDto;
import com.example.clinic2.dto.patientDto.PatientCreateDto;
import com.example.clinic2.dto.patientDto.PatientResponseDto;
import com.example.clinic2.entity.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MapperTest {

    @Test
    void patientMapper_mapsAllFieldsAndLists() {
        PatientCreateDto createDto = new PatientCreateDto("Alice", 29, "+94771234567");
        Patient entity = PatientMapper.toEntity(createDto);
        assertEquals("Alice", entity.getName());
        assertEquals(29, entity.getAge());
        assertEquals("+94771234567", entity.getPhone());

        entity.setId(7L);
        PatientResponseDto dto = PatientMapper.toDto(entity);
        assertEquals(7L, dto.getId());
        assertEquals("Alice", dto.getName());
        assertEquals(29, dto.getAge());
        assertEquals("+94771234567", dto.getPhone());

        PatientMapper.updateEntity(entity, new PatientCreateDto("Alice B", 30, "0771234567"));
        assertEquals("Alice B", entity.getName());
        assertEquals(30, entity.getAge());
        assertEquals("0771234567", entity.getPhone());

        assertTrue(PatientMapper.toDtoList(List.of()).isEmpty());
        assertEquals(1, PatientMapper.toDtoList(List.of(entity)).size());
    }

    @Test
    void doctorMapper_mapsAllFieldsAndDetails() {
        DoctorCreateDto createDto = new DoctorCreateDto("Dr. Kamal", "Cardiology", "kamal", "Password123!");
        Doctor entity = DoctorMapper.toEntity(createDto);
        assertEquals("Dr. Kamal", entity.getName());
        assertEquals("Cardiology", entity.getSpecialization());

        entity.setId(3L);
        DoctorResponseDto dto = DoctorMapper.toDto(entity);
        assertEquals(3L, dto.getId());
        assertEquals("Dr. Kamal", dto.getName());
        assertEquals("Cardiology", dto.getSpecialization());

        DoctorMapper.updateEntity(entity, new DoctorUpdateDto("Dr. Kamal P", "Neurology"));
        assertEquals("Dr. Kamal P", entity.getName());
        assertEquals("Neurology", entity.getSpecialization());

        List<PatientResponseDto> patients = List.of(new PatientResponseDto(1L, "John", 30, "0771111111"));
        DoctorDetailsDto details = DoctorMapper.toDetailsDto(entity, patients);
        assertEquals(3L, details.getId());
        assertEquals("Dr. Kamal P", details.getName());
        assertEquals(1, details.getPatients().size());

        assertTrue(DoctorMapper.toDtoList(List.of()).isEmpty());
    }

    @Test
    void appointmentMapper_mapsAllFieldsAndReschedules() {
        Doctor doc = new Doctor(2L, "Dr. Silva", "Dermatology", null);
        Patient pat = new Patient(4L, "Bob", 40, "0772222222", null);
        LocalDate date = LocalDate.now().plusDays(2);
        LocalTime time = LocalTime.of(10, 30);

        AppointmentCreateDto createDto = new AppointmentCreateDto(2L, 4L, date, time, "Rash");
        Appointment entity = AppointmentMapper.toEntity(pat, doc, createDto);
        assertEquals(AppointmentStatus.BOOKED, entity.getAppointmentStatus());
        assertEquals(date, entity.getAppointmentDate());
        assertEquals(time, entity.getStartTime());
        assertEquals("Rash", entity.getReason());

        entity.setId(15L);
        AppointmentResponseDto dto = AppointmentMapper.toDto(entity);
        assertEquals(15L, dto.getId());
        assertEquals(2L, dto.getDoctorId());
        assertEquals("Dr. Silva", dto.getDoctorName());
        assertEquals(4L, dto.getPatientId());
        assertEquals("Bob", dto.getPatientName());
        assertEquals(date, dto.getDate());
        assertEquals(time, dto.getTime());
        assertEquals("Rash", dto.getReason());
        assertEquals(AppointmentStatus.BOOKED, dto.getAppointmentStatus());

        LocalDate newDate = date.plusDays(1);
        LocalTime newTime = LocalTime.of(14, 0);
        AppointmentMapper.rescheduleAppointment(entity, new AppointmentUpdateDto(newDate, newTime));
        assertEquals(newDate, entity.getAppointmentDate());
        assertEquals(newTime, entity.getStartTime());
        assertEquals(1, AppointmentMapper.toDtoList(List.of(entity)).size());
    }
}
