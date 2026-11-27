package com.example.clinic2.integration;

import com.example.clinic2.entity.*;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.DoctorRepository;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import com.example.clinic2.support.TestDataHelper;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BusinessLogicAndNPlusOneTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private PatientRepository patientRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private TestDataHelper helper;
    private String adminToken;
    private Doctor doc;
    private Patient pat;

    @BeforeEach
    void setUp() throws Exception {
        appointmentRepository.deleteAll();
        userRepository.deleteAll();
        doctorRepository.deleteAll();
        patientRepository.deleteAll();

        helper = new TestDataHelper(userRepository, doctorRepository, patientRepository,
                appointmentRepository, passwordEncoder, objectMapper);
        helper.createAdmin("biz.admin", "AdminPass123!");
        doc = helper.createDoctorWithUser("Dr. Biz", "GP", "biz.doc", "DocPass123!");
        pat = helper.createPatientWithUser("Biz Pat", 30, "0771234567", "biz.pat", "PatPass123!");
        adminToken = helper.loginAndGetToken(mockMvc, "biz.admin", "AdminPass123!");
    }

    @Test
    void invalidStateTransitionsAndDeleteWithAppointments_return409() throws Exception {
        Appointment appt = helper.createAppointment(doc, pat, LocalDate.now().plusDays(1),
                LocalTime.of(10, 0), AppointmentStatus.BOOKED);

        // Delete doctor/patient with appointment -> 409
        mockMvc.perform(delete("/api/v1/doctors/" + doc.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/v1/patients/" + pat.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // Cancel then try to complete or reschedule -> 409
        mockMvc.perform(patch("/api/v1/appointments/" + appt.getId() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(patch("/api/v1/appointments/" + appt.getId() + "/complete")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/v1/appointments/" + appt.getId() + "/reschedule")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"%s\",\"time\":\"11:00:00\"}".formatted(LocalDate.now().plusDays(2))))
                .andExpect(status().isConflict());
    }

    @Test
    void listing25Appointments_doesNotTriggerNPlusOneQueries() throws Exception {
        LocalDate baseDate = LocalDate.now().plusDays(1);
        for (int i = 0; i < 25; i++) {
            LocalDate d = baseDate.plusDays(i / 8);
            LocalTime t = LocalTime.of(9 + (i % 8), 0);
            helper.createAppointment(doc, pat, d, t, AppointmentStatus.BOOKED);
        }

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        mockMvc.perform(get("/api/v1/appointments?size=25")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(25));

        long queryCount = stats.getPrepareStatementCount();
        assertTrue(queryCount <= 4, "Expected <= 4 SQL queries (no N+1), but got: " + queryCount);
    }
}
