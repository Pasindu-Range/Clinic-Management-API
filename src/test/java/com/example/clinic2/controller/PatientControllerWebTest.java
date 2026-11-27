package com.example.clinic2.controller;

import com.example.clinic2.dto.patientDto.PatientResponseDto;
import com.example.clinic2.exception.GlobalExceptionHandler;
import com.example.clinic2.security.CustomAccessDeniedHandler;
import com.example.clinic2.security.JwtAuthenticationEntryPoint;
import com.example.clinic2.security.SecurityConfig;
import com.example.clinic2.service.PatientService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PatientController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class})
@ActiveProfiles("test")
class PatientControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PatientService patientService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void getPatients_asPatient_returns403() throws Exception {
        mockMvc.perform(get("/api/v1/patients")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void addPatient_asAdmin_returns201() throws Exception {
        when(patientService.createPatient(any())).thenReturn(new PatientResponseDto(5L, "Jane", 28, "0771234567"));

        String body = """
                {
                  "name": "Jane",
                  "age": 28,
                  "phone": "0771234567"
                }
                """;

        mockMvc.perform(post("/api/v1/patients")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/patients/5")))
                .andExpect(jsonPath("$.id").value(5));
    }

    @Test
    void deletePatient_asAdmin_returns204() throws Exception {
        mockMvc.perform(delete("/api/v1/patients/5")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
    }
}
