package com.example.clinic2.security;

import com.example.clinic2.config.AppJwtProperties;
import com.example.clinic2.entity.*;
import com.example.clinic2.repo.AppointmentRepository;
import com.example.clinic2.repo.DoctorRepository;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import com.example.clinic2.support.TestDataHelper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndAuthorizationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private PatientRepository patientRepository;
    @Autowired private AppointmentRepository appointmentRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AppJwtProperties jwtProperties;

    private TestDataHelper helper;
    private String adminToken;
    private String doctorToken;
    private String p1Token;
    private String p2Token;
    private Doctor doctor1;
    private Doctor doctor2;
    private Patient patient1;
    private Patient patient2;
    private Appointment appt1;

    @BeforeEach
    void setUp() throws Exception {
        appointmentRepository.deleteAll();
        userRepository.deleteAll();
        doctorRepository.deleteAll();
        patientRepository.deleteAll();

        helper = new TestDataHelper(userRepository, doctorRepository, patientRepository,
                appointmentRepository, passwordEncoder, objectMapper);

        helper.createAdmin("sec.admin", "AdminPass123!");
        doctor1 = helper.createDoctorWithUser("Dr. One", "Cardiology", "sec.doc1", "DocPass123!");
        doctor2 = helper.createDoctorWithUser("Dr. Two", "Neurology", "sec.doc2", "DocPass123!");
        patient1 = helper.createPatientWithUser("Patient One", 25, "0771111111", "sec.pat1", "PatPass123!");
        patient2 = helper.createPatientWithUser("Patient Two", 30, "0772222222", "sec.pat2", "PatPass123!");

        appt1 = helper.createAppointment(doctor1, patient1, LocalDate.now().plusDays(1),
                LocalTime.of(10, 0), AppointmentStatus.BOOKED);

        adminToken = helper.loginAndGetToken(mockMvc, "sec.admin", "AdminPass123!");
        doctorToken = helper.loginAndGetToken(mockMvc, "sec.doc1", "DocPass123!");
        p1Token = helper.loginAndGetToken(mockMvc, "sec.pat1", "PatPass123!");
        p2Token = helper.loginAndGetToken(mockMvc, "sec.pat2", "PatPass123!");
    }

    @Test
    void protectedEndpointsWithoutToken_return401() throws Exception {
        mockMvc.perform(get("/api/v1/doctors")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/patients")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/appointments")).andExpect(status().isUnauthorized());
    }

    @Test
    void patientPermissions_enforcedStrictly() throws Exception {
        // Cannot create, update, delete doctors
        mockMvc.perform(post("/api/v1/doctors")
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dr X\",\"specialization\":\"GP\",\"username\":\"drx\",\"password\":\"Password123!\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/doctors/" + doctor1.getId())
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dr X\",\"specialization\":\"GP\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/doctors/" + doctor1.getId())
                        .header("Authorization", "Bearer " + p1Token))
                .andExpect(status().isForbidden());

        // Cannot access /doctors/{id}/patients
        mockMvc.perform(get("/api/v1/doctors/" + doctor1.getId() + "/patients")
                        .header("Authorization", "Bearer " + p1Token))
                .andExpect(status().isForbidden());

        // Cannot list all patients, read/update/delete other patient
        mockMvc.perform(get("/api/v1/patients")
                        .header("Authorization", "Bearer " + p1Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/patients/" + patient2.getId())
                        .header("Authorization", "Bearer " + p1Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/patients/" + patient2.getId())
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hack\",\"age\":20,\"phone\":\"0779999999\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/patients/" + patient2.getId())
                        .header("Authorization", "Bearer " + p1Token))
                .andExpect(status().isForbidden());

        // Cannot list all appointments, read/reschedule/status/delete other patient's appointment
        mockMvc.perform(get("/api/v1/appointments")
                        .header("Authorization", "Bearer " + p1Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/appointments/" + appt1.getId())
                        .header("Authorization", "Bearer " + p2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/appointments/" + appt1.getId() + "/reschedule")
                        .header("Authorization", "Bearer " + p2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"%s\",\"time\":\"11:00:00\"}".formatted(LocalDate.now().plusDays(2))))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/appointments/" + appt1.getId() + "/status?status=CANCELLED")
                        .header("Authorization", "Bearer " + p2Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/appointments/" + appt1.getId())
                        .header("Authorization", "Bearer " + p1Token))
                .andExpect(status().isForbidden());

        // Cannot book for another patient
        mockMvc.perform(post("/api/v1/appointments")
                        .header("Authorization", "Bearer " + p1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctorId\":%d,\"patientId\":%d,\"date\":\"%s\",\"time\":\"11:30:00\"}"
                                .formatted(doctor1.getId(), patient2.getId(), LocalDate.now().plusDays(1))))
                .andExpect(status().isForbidden());
    }

    @Test
    void doctorOwnership_enforcedForUpdateAndPatients() throws Exception {
        mockMvc.perform(put("/api/v1/doctors/" + doctor2.getId())
                        .header("Authorization", "Bearer " + doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hack\",\"specialization\":\"GP\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/doctors/" + doctor2.getId() + "/patients")
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/doctors/" + doctor1.getId() + "/patients")
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isOk());
    }

    @Test
    void jwtEdgeCases_expiredTamperedWrongKeyAndMissingBearerPrefix_return401() throws Exception {
        SecretKey key = new SecretKeySpec(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));

        // Expired token
        Instant past = Instant.now().minusSeconds(600);
        String expired = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject("sec.admin").claim("role", "ROLE_ADMIN")
                        .issuedAt(past.minusSeconds(60)).expiresAt(past).build()
        )).getTokenValue();

        mockMvc.perform(get("/api/v1/doctors").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());

        // Tampered token
        String tampered = adminToken.substring(0, adminToken.length() - 4) + "xxxx";
        mockMvc.perform(get("/api/v1/doctors").header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());

        // Wrong key token
        SecretKey otherKey = new SecretKeySpec("another-secret-key-at-least-32-bytes-long!".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        String wrongKeyToken = new NimbusJwtEncoder(new ImmutableSecret<>(otherKey)).encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject("sec.admin").claim("role", "ROLE_ADMIN")
                        .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build()
        )).getTokenValue();

        mockMvc.perform(get("/api/v1/doctors").header("Authorization", "Bearer " + wrongKeyToken))
                .andExpect(status().isUnauthorized());

        // Missing Bearer prefix
        mockMvc.perform(get("/api/v1/doctors").header("Authorization", adminToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void restartSimulation_tokenSurvivesNewDecoderWithSameSecret() {
        SecretKey freshKey = new SecretKeySpec(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtDecoder freshDecoder = NimbusJwtDecoder.withSecretKey(freshKey).macAlgorithm(MacAlgorithm.HS256).build();

        Jwt decoded = freshDecoder.decode(adminToken);
        assertEquals("sec.admin", decoded.getSubject());
        assertEquals("ROLE_ADMIN", decoded.getClaimAsString("role"));
    }

    @Test
    void passwordsAreHashedWithBcryptAndNeverExposedInResponses() throws Exception {
        User admin = userRepository.findByUsername("sec.admin").orElseThrow();
        assertTrue(admin.getPassword().startsWith("$2"));

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"sec.admin\",\"password\":\"AdminPass123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertFalse(loginResult.getResponse().getContentAsString().contains(admin.getPassword()));
    }
}
