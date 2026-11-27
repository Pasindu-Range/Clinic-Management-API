package com.example.clinic2.controller;

import com.example.clinic2.dto.appointmentdto.AppointmentResponseDto;
import com.example.clinic2.entity.AppointmentStatus;
import com.example.clinic2.exception.GlobalExceptionHandler;
import com.example.clinic2.security.CustomAccessDeniedHandler;
import com.example.clinic2.security.JwtAuthenticationEntryPoint;
import com.example.clinic2.security.SecurityConfig;
import com.example.clinic2.service.AppointmentService;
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

import java.time.LocalDate;
import java.time.LocalTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AppointmentController.class)
@Import({SecurityConfig.class, JwtAuthenticationEntryPoint.class, CustomAccessDeniedHandler.class, GlobalExceptionHandler.class})
@ActiveProfiles("test")
class AppointmentControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AppointmentService appointmentService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void createAppointment_asPatient_returns201() throws Exception {
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        when(appointmentService.createAppointment(any(), any())).thenReturn(
                new AppointmentResponseDto(10L, 1L, "Dr. Kamal", 2L, "John",
                        tomorrow, LocalTime.of(10, 0), "Checkup", AppointmentStatus.BOOKED)
        );

        String body = """
                {
                  "doctorId": 1,
                  "date": "%s",
                  "time": "10:00:00",
                  "reason": "Checkup"
                }
                """.formatted(tomorrow);

        mockMvc.perform(post("/api/v1/appointments")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.endsWith("/api/v1/appointments/10")))
                .andExpect(jsonPath("$.id").value(10));
    }

    @Test
    void completeAppointment_asPatient_returns403() throws Exception {
        mockMvc.perform(patch("/api/v1/appointments/10/complete")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PATIENT"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void rescheduleAppointment_asPatient_returns204() throws Exception {
        LocalDate future = LocalDate.now().plusDays(2);
        String body = """
                {
                  "date": "%s",
                  "time": "11:00:00"
                }
                """.formatted(future);

        mockMvc.perform(patch("/api/v1/appointments/10/reschedule")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PATIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNoContent());
    }
}
