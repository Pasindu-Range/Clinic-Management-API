package com.example.clinic2.controller;

import com.example.clinic2.dto.patientDto.PatientCreateDto;
import com.example.clinic2.dto.patientDto.PatientResponseDto;
import com.example.clinic2.service.PatientService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/patients")
@Tag(name = "Patients", description = "Patient profiles, search, and management")
public class PatientController {
    private final PatientService patientService;

    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    @Operation(summary = "Get the authenticated patient's profile")
    @ApiResponse(responseCode = "200", description = "Profile retrieved")
    public ResponseEntity<PatientResponseDto> getMyProfile(Authentication authentication) {
        return ResponseEntity.ok(patientService.getMyProfile(authentication));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    @Operation(summary = "Update the authenticated patient's profile")
    @ApiResponse(responseCode = "200", description = "Profile updated")
    public ResponseEntity<PatientResponseDto> updateMyProfile(
            @Valid @RequestBody PatientCreateDto dto,
            Authentication authentication) {
        return ResponseEntity.ok(patientService.updateMyProfile(dto, authentication));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @Operation(summary = "List patients (paginated; DOCTOR sees only patients with appointments)")
    @ApiResponse(responseCode = "200", description = "Patients retrieved")
    public ResponseEntity<Page<PatientResponseDto>> getPatients(
            @PageableDefault(size = 10, sort = "name") Pageable pageable,
            Authentication authentication) {
        return ResponseEntity.ok(patientService.getAll(pageable, authentication));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'PATIENT')")
    @Operation(summary = "Get a patient by ID (subject to ownership/appointment access)")
    @ApiResponse(responseCode = "200", description = "Patient retrieved")
    @ApiResponse(responseCode = "403", description = "Forbidden")
    @ApiResponse(responseCode = "404", description = "Patient not found")
    public ResponseEntity<PatientResponseDto> getPatientById(
            @PathVariable Long id,
            Authentication authentication) {
        return ResponseEntity.ok(patientService.getById(id, authentication));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a patient record (ADMIN only)")
    @ApiResponse(responseCode = "201", description = "Patient created")
    public ResponseEntity<PatientResponseDto> addPatient(@Valid @RequestBody PatientCreateDto dto) {
        PatientResponseDto created = patientService.createPatient(dto);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PATIENT')")
    @Operation(summary = "Update a patient record (ADMIN or own PATIENT)")
    @ApiResponse(responseCode = "200", description = "Patient updated")
    @ApiResponse(responseCode = "403", description = "Forbidden")
    @ApiResponse(responseCode = "404", description = "Patient not found")
    public ResponseEntity<PatientResponseDto> updatePatient(
            @PathVariable Long id,
            @Valid @RequestBody PatientCreateDto dto,
            Authentication authentication) {
        return ResponseEntity.ok(patientService.updatePatient(id, dto, authentication));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a patient record (ADMIN only)")
    @ApiResponse(responseCode = "204", description = "Patient deleted")
    @ApiResponse(responseCode = "404", description = "Patient not found")
    @ApiResponse(responseCode = "409", description = "Patient has existing appointments")
    public ResponseEntity<Void> deletePatient(@PathVariable Long id) {
        patientService.deletePatient(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR')")
    @Operation(summary = "Search patients by name (DOCTOR sees only patients with appointments)")
    @ApiResponse(responseCode = "200", description = "Patients retrieved")
    public ResponseEntity<Page<PatientResponseDto>> searchPatients(
            @RequestParam String name,
            @PageableDefault(size = 10, sort = "name") Pageable pageable,
            Authentication authentication) {

        return ResponseEntity.ok(
                patientService.searchPatients(name, pageable, authentication)
        );
    }
}
