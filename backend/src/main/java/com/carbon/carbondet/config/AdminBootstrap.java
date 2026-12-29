package com.carbon.carbondet.config;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminBootstrap implements CommandLineRunner {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;
    private final String name;

    public AdminBootstrap(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${carbon.admin.email:}") String email,
            @Value("${carbon.admin.password:}") String password,
            @Value("${carbon.admin.name:Carbon Tracker Administrator}") String name) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email.trim().toLowerCase();
        this.password = password;
        this.name = name;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (email.isBlank() && password.isBlank()) {
            return;
        }
        if (email.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Both CARBON_ADMIN_EMAIL and CARBON_ADMIN_PASSWORD must be configured together");
        }

        User admin = userRepository.findByEmail(email).orElseGet(User::new);
        admin.setEmail(email);
        admin.setName(name);
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setPasswordHash(passwordEncoder.encode(password));
        userRepository.save(admin);
    }
}
