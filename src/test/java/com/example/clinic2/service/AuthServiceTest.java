package com.example.clinic2.service;

import com.example.clinic2.dto.auth.ChangePasswordRequest;
import com.example.clinic2.dto.auth.LoginRequest;
import com.example.clinic2.dto.auth.LoginResponse;
import com.example.clinic2.dto.auth.RegisterRequest;
import com.example.clinic2.entity.Patient;
import com.example.clinic2.entity.Role;
import com.example.clinic2.entity.User;
import com.example.clinic2.exception.ConflictException;
import com.example.clinic2.repo.PatientRepository;
import com.example.clinic2.repo.UserRepository;
import com.example.clinic2.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtService jwtService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private PatientRepository patientRepository;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                authenticationManager, jwtService, userRepository, passwordEncoder, patientRepository);
    }

    @Test
    void register_normalizesUsernameAndSavesPatient() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername(" John.Doe ");
        req.setPassword("Password123!");
        req.setName("John Doe");
        req.setAge(30);
        req.setPhone("+94771234567");

        when(userRepository.findByUsername("john.doe")).thenReturn(Optional.empty());
        when(patientRepository.save(any(Patient.class))).thenAnswer(inv -> inv.getArgument(0));
        when(passwordEncoder.encode("Password123!")).thenReturn("encoded");

        authService.register(req);

        verify(userRepository).saveAndFlush(argThat(u ->
                u.getUsername().equals("john.doe") && u.getRole() == Role.PATIENT));
    }

    @Test
    void register_duplicateUsername_throwsConflict() {
        RegisterRequest req = new RegisterRequest();
        req.setUsername("john.doe");
        when(userRepository.findByUsername("john.doe")).thenReturn(Optional.of(new User()));

        assertThrows(ConflictException.class, () -> authService.register(req));
    }

    @Test
    void login_returnsStructuredLoginResponse() {
        LoginRequest req = new LoginRequest();
        req.setUsername(" John.Doe ");
        req.setPassword("Password123!");

        Authentication auth = new TestingAuthenticationToken("john.doe", null, "ROLE_PATIENT");
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(jwtService.generateToken(auth)).thenReturn("jwt-token");
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);

        LoginResponse res = authService.login(req);

        assertEquals("jwt-token", res.getToken());
        assertEquals("Bearer", res.getTokenType());
        assertEquals(3600L, res.getExpiresInSeconds());
        assertEquals("ROLE_PATIENT", res.getRole());
    }

    @Test
    void changePassword_wrongOldPassword_throwsBadCredentials() {
        User user = new User();
        user.setUsername("john.doe");
        user.setPassword("hashed");

        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setOldPassword("wrong");
        req.setNewPassword("NewPassword123!");

        when(userRepository.findByUsername("john.doe")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThrows(BadCredentialsException.class, () -> authService.changePassword("john.doe", req));
    }
}
