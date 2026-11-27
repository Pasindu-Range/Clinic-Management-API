package com.example.clinic2.validation;

import com.example.clinic2.entity.Doctor;
import com.example.clinic2.entity.Patient;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.DoctorRepository;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import com.example.clinic2.support.TestDataHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ValidationAndEdgeCaseTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private PatientRepository patientRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private TestDataHelper helper;
    private String adminToken;
    private String patientToken;
    private Doctor doc1;

    @BeforeEach
    void setUp() throws Exception {
        appointmentRepository.deleteAll();
        userRepository.deleteAll();
        doctorRepository.deleteAll();
        patientRepository.deleteAll();

        helper = new TestDataHelper(userRepository, doctorRepository, patientRepository,
                appointmentRepository, passwordEncoder, objectMapper);
        helper.createAdmin("val.admin", "AdminPass123!");
        doc1 = helper.createDoctorWithUser("Dr. Kamal Perera", "Cardiology", "val.doc", "DocPass123!");
        helper.createDoctorWithUser("Dr. Kamal Silva", "Dermatology", "val.doc2", "DocPass123!");
        helper.createPatientWithUser("Val Patient", 25, "0771234567", "val.pat", "PatPass123!");

        adminToken = helper.loginAndGetToken(mockMvc, "val.admin", "AdminPass123!");
        patientToken = helper.loginAndGetToken(mockMvc, "val.pat", "PatPass123!");
    }

    @Test
    void phoneEdgeCases_localAndE164AcceptedAndPreserved() throws Exception {
        for (String phone : new String[]{"0771234567", "+94771234567"}) {
            mockMvc.perform(post("/api/v1/patients")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Phone Test\",\"age\":25,\"phone\":\"%s\"}".formatted(phone)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.phone").value(phone));
        }
    }

    @Test
    @Tag("known-bug") // Phone regex requires '+' or leading '0', rejecting valid international numbers without '+' like '94771234567'
    void phoneEdgeCase_countryCodeWithoutPlus_shouldBeAccepted() throws Exception {
        mockMvc.perform(post("/api/v1/patients")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Phone Test\",\"age\":25,\"phone\":\"94771234567\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void malformedJsonInvalidEnumInvalidDateAndUnknownSort_return400() throws Exception {
        // Malformed JSON
        mockMvc.perform(post("/api/v1/doctors")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Invalid enum on status
        mockMvc.perform(patch("/api/v1/appointments/1/status?status=INVALID_ENUM")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Invalid date format
        mockMvc.perform(get("/api/v1/doctors/" + doc1.getId() + "/availability?date=not-a-date")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // Unknown sort property
        mockMvc.perform(get("/api/v1/doctors?sort=nonExistentField")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void doctorSearch_withBothNameAndSpecialization_filtersByBoth() throws Exception {
        mockMvc.perform(get("/api/v1/doctors/search?name=Kamal&specialization=Cardiology")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Dr. Kamal Perera"));
    }

    @Test
    void appointmentInPast_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/appointments")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":%d,\"date\":\"%s\",\"time\":\"10:00:00\"}"
                                .formatted(doc1.getId(), LocalDate.now().minusDays(1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
