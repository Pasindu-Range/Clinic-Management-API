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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PatientRepository patientRepository;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            PatientRepository patientRepository) {

        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.patientRepository = patientRepository;
    }

    public LoginResponse login(LoginRequest request) {
        String normalizedUsername = normalizeUsername(request.getUsername());

        Authentication authentication = new UsernamePasswordAuthenticationToken(
                normalizedUsername,
                request.getPassword()
        );

        Authentication authenticated = authenticationManager.authenticate(authentication);
        String token = jwtService.generateToken(authenticated);
        String role = authenticated.getAuthorities().iterator().next().getAuthority();

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                role
        );
    }

    @Transactional
    public void register(RegisterRequest request) {
        String normalizedUsername = normalizeUsername(request.getUsername());

        if (userRepository.findByUsername(normalizedUsername).isPresent()) {
            throw new ConflictException("Username already exists");
        }

        Patient patient = new Patient();
        patient.setName(request.getName());
        patient.setAge(request.getAge());
        patient.setPhone(request.getPhone());

        Patient savedPatient = patientRepository.save(patient);

        User user = new User();
        user.setUsername(normalizedUsername);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.PATIENT);
        user.setPatient(savedPatient);

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Username already exists");
        }
    }

    @Transactional
    public void changePassword(String username, ChangePasswordRequest request) {
        String normalizedUsername = normalizeUsername(username);
        User user = userRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BadCredentialsException("Current password is incorrect");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
    }

    private String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
