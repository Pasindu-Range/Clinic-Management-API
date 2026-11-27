package com.example.clinic2.controller;

import com.example.clinic2.dto.appointmentdto.AppointmentResponseDto;
import com.example.clinic2.dto.doctorDto.DoctorAvailabilityDto;
import com.example.clinic2.dto.doctorDto.DoctorCreateDto;
import com.example.clinic2.dto.doctorDto.DoctorDetailsDto;
import com.example.clinic2.dto.doctorDto.DoctorResponseDto;
import com.example.clinic2.dto.doctorDto.DoctorUpdateDto;
import com.example.clinic2.service.DoctorService;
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

@RestController
@RequestMapping("/api/v1/doctors")
@Tag(name = "Doctors", description = "Doctor profiles, search, availability, and patient lists")
public class DoctorController {
    private final DoctorService doctorService;

    public DoctorController(DoctorService doctorService) {
        this.doctorService = doctorService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List doctors (paginated)")
    @ApiResponse(responseCode = "200", description = "Doctors retrieved")
    public ResponseEntity<Page<DoctorResponseDto>> getAllDoctors(
            @PageableDefault(size = 10, sort = "name") Pageable pageable) {
        return ResponseEntity.ok(doctorService.getAllDoctors(pageable));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "Get the authenticated doctor's profile")
    @ApiResponse(responseCode = "200", description = "Doctor profile retrieved")
    public ResponseEntity<DoctorResponseDto> getMyProfile(Authentication authentication) {
        return ResponseEntity.ok(doctorService.getMyProfile(authentication));
    }

    @GetMapping("/me/appointments")
    @PreAuthorize("hasRole('DOCTOR')")
    @Operation(summary = "List appointments for the authenticated doctor")
    @ApiResponse(responseCode = "200", description = "Doctor appointments retrieved")
    public ResponseEntity<Page<AppointmentResponseDto>> getMyAppointments(
            @PageableDefault(size = 10, sort = "appointmentDate") Pageable pageable,
            Authentication authentication) {
        return ResponseEntity.ok(doctorService.getMyAppointments(pageable, authentication));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get a doctor by ID")
    @ApiResponse(responseCode = "200", description = "Doctor retrieved")
    @ApiResponse(responseCode = "404", description = "Doctor not found")
    public ResponseEntity<DoctorResponseDto> getDoctorById(@PathVariable Long id) {
        return ResponseEntity.ok(doctorService.getDoctorById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a doctor and linked DOCTOR user account (ADMIN only)")
    @ApiResponse(responseCode = "201", description = "Doctor created")
    @ApiResponse(responseCode = "409", description = "Username already exists")
    public ResponseEntity<DoctorResponseDto> createDoctor(@Valid @RequestBody DoctorCreateDto dto) {
        DoctorResponseDto created = doctorService.createDoctor(dto);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @Operation(summary = "Update a doctor profile (ADMIN or own DOCTOR)")
    @ApiResponse(responseCode = "200", description = "Doctor updated")
    @ApiResponse(responseCode = "403", description = "Forbidden")
    @ApiResponse(responseCode = "404", description = "Doctor not found")
    public ResponseEntity<DoctorResponseDto> updateDoctor(
            @PathVariable Long id,
            @Valid @RequestBody DoctorUpdateDto dto,
            Authentication authentication) {
        return ResponseEntity.ok(doctorService.updateDoctor(id, dto, authentication));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a doctor (ADMIN only)")
    @ApiResponse(responseCode = "204", description = "Doctor deleted")
    @ApiResponse(responseCode = "404", description = "Doctor not found")
    @ApiResponse(responseCode = "409", description = "Doctor has existing appointments")
    public ResponseEntity<Void> deleteDoctor(@PathVariable Long id) {
        doctorService.deleteDoctor(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/search")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Search doctors by name and/or specialization")
    @ApiResponse(responseCode = "200", description = "Doctors retrieved")
    public ResponseEntity<Page<DoctorResponseDto>> searchDoctors(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String specialization,
            @PageableDefault(size = 10, sort = "name") Pageable pageable) {

        return ResponseEntity.ok(
                doctorService.searchDoctors(name, specialization, pageable)
        );
    }

    @GetMapping("/{id}/patients")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @Operation(summary = "Get patients who have appointments with a doctor (ADMIN or own DOCTOR)")
    @ApiResponse(responseCode = "200", description = "Doctor details with patients retrieved")
    @ApiResponse(responseCode = "403", description = "Forbidden")
    @ApiResponse(responseCode = "404", description = "Doctor not found")
    public ResponseEntity<DoctorDetailsDto> getDoctorDetails(
            @PathVariable Long id,
            Authentication authentication) {

        return ResponseEntity.ok(
                doctorService.getDoctorDetails(id, authentication)
        );
    }

    @GetMapping("/{id}/availability")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get available booking slots for a doctor on a given date")
    @ApiResponse(responseCode = "200", description = "Available slots retrieved")
    @ApiResponse(responseCode = "400", description = "Invalid date")
    @ApiResponse(responseCode = "404", description = "Doctor not found")
    public ResponseEntity<DoctorAvailabilityDto> getDoctorAvailability(
            @PathVariable Long id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(doctorService.getDoctorAvailability(id, date));
    }
}
