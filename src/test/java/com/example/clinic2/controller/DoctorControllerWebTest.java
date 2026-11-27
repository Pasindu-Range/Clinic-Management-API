package com.example.clinic2.controller;

import com.example.clinic2.dto.doctorDto.DoctorResponseDto;
import com.example.clinic2.exception.GlobalExceptionHandler;
import com.example.clinic2.security.CustomAccessDeniedHandler;
import com.example.clinic2.security.JwtAuthenticationEntryPoint;
import com.example.clinic2.security.SecurityConfig;
import com.example.clinic2.service.DoctorService;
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

@WebMvcTest(DoctorController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class})
@ActiveProfiles("test")
class DoctorControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DoctorService doctorService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void getDoctors_unauthenticated_returns401Json() throws Exception {
        mockMvc.perform(get("/api/v1/doctors"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void createDoctor_asPatient_returns403Json() throws Exception {
        String body = """
                {
                  "name": "Dr. Kamal",
                  "specialization": "Cardiology",
                  "username": "dr.kamal",
                  "password": "Password123!"
                }
                """;

        mockMvc.perform(post("/api/v1/doctors")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void createDoctor_asAdmin_returns201WithLocation() throws Exception {
        when(doctorService.createDoctor(any())).thenReturn(new DoctorResponseDto(1L, "Dr. Kamal", "Cardiology"));

        String body = """
                {
                  "name": "Dr. Kamal",
                  "specialization": "Cardiology",
                  "username": "dr.kamal",
                  "password": "Password123!"
                }
                """;

        mockMvc.perform(post("/api/v1/doctors")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/doctors/1")))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void deleteDoctor_asAdmin_returns204() throws Exception {
        mockMvc.perform(delete("/api/v1/doctors/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
    }
}
