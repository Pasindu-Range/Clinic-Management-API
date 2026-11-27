package com.example.clinic2.config;

import com.example.clinic2.entity.Role;
import com.example.clinic2.entity.User;
import com.example.clinic2.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class AdminDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminDataSeeder.class);

    private final AppAdminProperties adminProperties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminDataSeeder(AppAdminProperties adminProperties,
                           UserRepository userRepository,
                           PasswordEncoder passwordEncoder) {
        this.adminProperties = adminProperties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        String rawUsername = adminProperties.getUsername();
        String rawPassword = adminProperties.getPassword();

        if (rawUsername == null || rawUsername.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            return;
        }

        String normalizedUsername = rawUsername.trim().toLowerCase(Locale.ROOT);

        if (userRepository.findByUsername(normalizedUsername).isEmpty()) {
            User admin = new User();
            admin.setUsername(normalizedUsername);
            admin.setPassword(passwordEncoder.encode(rawPassword));
            admin.setRole(Role.ADMIN);
            userRepository.save(admin);
            log.info("Seeded default ADMIN user '{}'", normalizedUsername);
        }
    }
}
