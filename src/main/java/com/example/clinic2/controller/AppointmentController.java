package com.example.clinic2.controller;

import com.example.clinic2.dto.appointmentdto.AppointmentCreateDto;
import com.example.clinic2.dto.appointmentdto.AppointmentResponseDto;
import com.example.clinic2.dto.appointmentdto.AppointmentUpdateDto;
import com.example.clinic2.entity.AppointmentStatus;
import com.example.clinic2.service.AppointmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/appointments")
@Tag(name = "Appointments", description = "Appointment booking, rescheduling, status transitions, and search")
public class AppointmentController {

    private final AppointmentService appointmentService;

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @Operation(summary = "List appointments (ADMIN sees all; DOCTOR sees own)")
    @ApiResponse(responseCode = "200", description = "Appointments retrieved")
    public ResponseEntity<Page<AppointmentResponseDto>> getAllAppointments(
            @PageableDefault(size = 10, sort = "appointmentDate") Pageable pageable,
            Authentication authentication) {

        return ResponseEntity.ok(
                appointmentService.getAllAppointments(pageable, authentication)
        );
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @Operation(summary = "Search appointments with optional filters, respecting role ownership")
    @ApiResponse(responseCode = "200", description = "Appointments retrieved")
    @ApiResponse(responseCode = "403", description = "Forbidden")
    public ResponseEntity<Page<AppointmentResponseDto>> searchAppointments(
            @RequestParam(required = false) Long doctorId,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) AppointmentStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @PageableDefault(size = 10, sort = "appointmentDate") Pageable pageable,
            Authentication authentication) {

        return ResponseEntity.ok(
                appointmentService.searchAppointments(
                        doctorId, patientId, status, fromDate, toDate, pageable, authentication)
        );
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('DOCTOR', 'PATIENT')")
    @Operation(summary = "List appointments for the authenticated doctor or patient")
    @ApiResponse(responseCode = "200", description = "Appointments retrieved")
    public ResponseEntity<List<AppointmentResponseDto>> getMyAppointments(
            Authentication authentication) {

        return ResponseEntity.ok(
                appointmentService.getMyAppointments(authentication)
        );
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @Operation(summary = "Get an appointment by ID (subject to ownership)")
    @ApiResponse(responseCode = "200", description = "Appointment retrieved")
    @ApiResponse(responseCode = "403", description = "Forbidden")
    @ApiResponse(responseCode = "404", description = "Appointment not found")
    public ResponseEntity<AppointmentResponseDto> getAppointmentById(
            @PathVariable Long id,
            Authentication authentication) {

        return ResponseEntity.ok(
                appointmentService.getAppointmentById(id, authentication)
        );
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    @Operation(summary = "Book an appointment (ADMIN for any patient; PATIENT for self)")
    @ApiResponse(responseCode = "201", description = "Appointment booked")
    @ApiResponse(responseCode = "400", description = "Invalid slot or validation error")
    @ApiResponse(responseCode = "409", description = "Time slot conflict")
    public ResponseEntity<AppointmentResponseDto> createAppointment(
            @Valid @RequestBody AppointmentCreateDto dto,
            Authentication authentication) {

        AppointmentResponseDto response =
                appointmentService.createAppointment(dto, authentication);

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.getId())
                .toUri();

        return ResponseEntity
                .created(location)
                .body(response);
    }

    @PatchMapping("/{id}/reschedule")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @Operation(summary = "Reschedule a BOOKED appointment")
    @ApiResponse(responseCode = "204", description = "Appointment rescheduled")
    @ApiResponse(responseCode = "400", description = "Invalid slot")
    @ApiResponse(responseCode = "409", description = "Slot conflict or non-BOOKED status")
    public ResponseEntity<Void> rescheduleAppointment(
            @PathVariable Long id,
            @Valid @RequestBody AppointmentUpdateDto dto,
            Authentication authentication) {

        appointmentService.rescheduleAppointment(id, dto, authentication);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @Operation(summary = "Update appointment status (BOOKED -> CANCELLED or COMPLETED)")
    @ApiResponse(responseCode = "204", description = "Status updated")
    @ApiResponse(responseCode = "403", description = "Forbidden transition for role")
    @ApiResponse(responseCode = "409", description = "Invalid state transition")
    public ResponseEntity<Void> updateAppointmentStatus(
            @PathVariable Long id,
            @RequestParam AppointmentStatus status,
            Authentication authentication) {

        appointmentService.updateAppointmentStatus(id, status, authentication);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @Operation(summary = "Cancel a BOOKED appointment")
    @ApiResponse(responseCode = "204", description = "Appointment cancelled")
    @ApiResponse(responseCode = "409", description = "Invalid state transition")
    public ResponseEntity<Void> cancelAppointment(
            @PathVariable Long id,
            Authentication authentication) {

        appointmentService.updateAppointmentStatus(id, AppointmentStatus.CANCELLED, authentication);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @Operation(summary = "Mark a BOOKED appointment as COMPLETED (on or after appointment date)")
    @ApiResponse(responseCode = "204", description = "Appointment completed")
    @ApiResponse(responseCode = "409", description = "Invalid state transition or future appointment")
    public ResponseEntity<Void> completeAppointment(
            @PathVariable Long id,
            Authentication authentication) {

        appointmentService.updateAppointmentStatus(id, AppointmentStatus.COMPLETED, authentication);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete an appointment (ADMIN only)")
    @ApiResponse(responseCode = "204", description = "Appointment deleted")
    @ApiResponse(responseCode = "404", description = "Appointment not found")
    public ResponseEntity<Void> deleteAppointment(
            @PathVariable Long id) {

        appointmentService.deleteAppointment(id);
        return ResponseEntity.noContent().build();
    }
}
