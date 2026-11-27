package com.example.clinic2.security;

import com.example.clinic2.config.AppJwtProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    @Test
    void generateToken_containsSubjectRoleAndOneHourExpiry() {
        String secret = "test-secret-key-must-be-at-least-32-characters-long";
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");

        AppJwtProperties props = new AppJwtProperties();
        props.setSecret(secret);
        props.setExpirationMinutes(60);

        JwtService jwtService = new JwtService(new NimbusJwtEncoder(new ImmutableSecret<>(key)), props);
        TestingAuthenticationToken auth = new TestingAuthenticationToken("alice", null, "ROLE_PATIENT");

        String token = jwtService.generateToken(auth);
        assertNotNull(token);

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        Jwt decoded = decoder.decode(token);

        assertEquals("alice", decoded.getSubject());
        assertEquals("ROLE_PATIENT", decoded.getClaimAsString("role"));
        long ttlSeconds = Duration.between(decoded.getIssuedAt(), decoded.getExpiresAt()).getSeconds();
        assertEquals(3600L, ttlSeconds);
    }
}
