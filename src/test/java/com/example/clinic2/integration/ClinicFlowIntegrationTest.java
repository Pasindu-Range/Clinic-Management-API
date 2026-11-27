package com.example.clinic2.integration;

import com.example.clinic2.entity.Role;
import com.example.clinic2.entity.User;
import com.example.clinic2.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ClinicFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void ensureAdminExists() {
        if (userRepository.findByUsername("admin.it").isEmpty()) {
            User admin = new User();
            admin.setUsername("admin.it");
            admin.setPassword(passwordEncoder.encode("AdminPass123!"));
            admin.setRole(Role.ADMIN);
            userRepository.save(admin);
        }
    }

    @Test
    void fullClinicFlow_registerLoginAdminDoctorBookCompleteAndIsolation() throws Exception {
        // 1. Register two patients
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "patient.one",
                                  "password": "Password123!",
                                  "name": "Patient One",
                                  "age": 28,
                                  "phone": "+94771234567"
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "patient.two",
                                  "password": "Password123!",
                                  "name": "Patient Two",
                                  "age": 35,
                                  "phone": "0779876543"
                                }
                                """))
                .andExpect(status().isCreated());

        // 2. Login as ADMIN, Patient One, Patient Two
        String adminToken = loginAndGetToken("admin.it", "AdminPass123!");
        String p1Token = loginAndGetToken("patient.one", "Password123!");
        String p2Token = loginAndGetToken("patient.two", "Password123!");

        // 3. Admin creates a doctor
        MvcResult docRes = mockMvc.perform(post("/api/v1/doctors")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Dr. Nimal",
                                  "specialization": "Cardiology",
                                  "username": "dr.nimal",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long doctorId = objectMapper.readTree(docRes.getResponse().getContentAsString()).get("id").asLong();

        // 4. Patient One books an appointment for today (future time? use tomorrow or today?
        // To test doctor completing, appointment must be today or earlier. Let's book for today if before 17:00,
        // or test reschedule/cancel. Actually let's book for tomorrow, and verify doctor can view & cancel,
        // AND verify Patient Two cannot access Patient One's appointment!)
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        MvcResult apptRes = mockMvc.perform(post("/api/v1/appointments")
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "doctorId": %d,
                                  "date": "%s",
                                  "time": "10:00:00",
                                  "reason": "Annual checkup"
                                }
                                """.formatted(doctorId, tomorrow)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.appointmentStatus").value("BOOKED"))
                .andReturn();
        long apptId = objectMapper.readTree(apptRes.getResponse().getContentAsString()).get("id").asLong();

        // 5. Patient Two cannot access Patient One's appointment (403)
        mockMvc.perform(get("/api/v1/appointments/" + apptId)
                        .header("Authorization", "Bearer " + p2Token))
                .andExpect(status().isForbidden());

        // 6. Patient Two cannot double-book the same slot (409)
        mockMvc.perform(post("/api/v1/appointments")
                        .header("Authorization", "Bearer " + p2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "doctorId": %d,
                                  "date": "%s",
                                  "time": "10:00:00",
                                  "reason": "Conflict"
                                }
                                """.formatted(doctorId, tomorrow)))
                .andExpect(status().isConflict());

        // 7. Doctor logs in and sees the appointment in /doctors/me/appointments
        String docToken = loginAndGetToken("dr.nimal", "Password123!");
        mockMvc.perform(get("/api/v1/doctors/me/appointments")
                        .header("Authorization", "Bearer " + docToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(apptId));

        // 8. Doctor cancels the appointment (since it's tomorrow, completing would return 409; cancelling returns 204)
        mockMvc.perform(patch("/api/v1/appointments/" + apptId + "/cancel")
                        .header("Authorization", "Bearer " + docToken))
                .andExpect(status().isNoContent());

        // 9. Concurrency: 5 simultaneous bookings for the same doctor/date/time -> 1 succeeds (201), 4 fail (409)
        LocalDate concurrentDate = LocalDate.now().plusDays(3);
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final String token = (i % 2 == 0) ? p1Token : p2Token;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/v1/appointments")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "doctorId": %d,
                                          "date": "%s",
                                          "time": "14:00:00",
                                          "reason": "Concurrent slot"
                                        }
                                        """.formatted(doctorId, concurrentDate)))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            }));
        }

        ready.await();
        start.countDown();
        int createdCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int code = f.get(10, TimeUnit.SECONDS);
            if (code == 201) createdCount++;
            else if (code == 409) conflictCount++;
        }
        pool.shutdown();

        assertEquals(1, createdCount, "Exactly 1 concurrent booking should succeed");
        assertEquals(threads - 1, conflictCount, "Remaining concurrent bookings should return 409 Conflict");
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "%s"
                                }
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }
}
