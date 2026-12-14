package com.food.auth.service;

import com.food.auth.entity.Role;
import com.food.auth.entity.User;
import com.food.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the admin account on first start (admins cannot register themselves), and a demo restaurant owner if demo data is on. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.email}") private String adminEmail;
    @Value("${app.admin.password}") private String adminPassword;
    @Value("${app.seed.demo-data:false}") private boolean demoData;

    @Override
    public void run(String... args) {
        if (!userRepository.existsByEmail(adminEmail)) {
            User admin = new User();
            admin.setName("Administrator");
            admin.setEmail(adminEmail);
            admin.setPassword(passwordEncoder.encode(adminPassword));
            admin.setRole(Role.ADMIN);
            userRepository.save(admin);
            log.info("Created admin user {}", adminEmail);
        }
        // Demo owner: created right after the admin, so on a fresh database it gets id 2, which the
        // restaurant-service demo data refers to. Only when demo data is enabled.
        if (demoData && !userRepository.existsByEmail("owner@food.com")) {
            User owner = new User();
            owner.setName("Demo Owner");
            owner.setEmail("owner@food.com");
            owner.setPassword(passwordEncoder.encode("Owner@12345"));
            owner.setRole(Role.RESTAURANT_OWNER);
            userRepository.save(owner);
            log.info("Created demo restaurant owner owner@food.com");
        }
    }
}
