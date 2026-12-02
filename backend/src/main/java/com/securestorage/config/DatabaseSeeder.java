package com.securestorage.config;

import com.securestorage.model.Role;
import com.securestorage.model.User;
import com.securestorage.repository.RoleRepository;
import com.securestorage.repository.UserRepository;
import com.securestorage.service.crypto.KeyManagementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class DatabaseSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseSeeder.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private KeyManagementService keyManagementService;

    @Override
    public void run(String... args) throws Exception {
        seedRoles();
        seedAdminUser();
    }

    private void seedRoles() {
        if (roleRepository.findByName("ROLE_USER").isEmpty()) {
            roleRepository.save(Role.builder().name("ROLE_USER").build());
            logger.info("Created ROLE_USER");
        }
        
        if (roleRepository.findByName("ROLE_ADMIN").isEmpty()) {
            roleRepository.save(Role.builder().name("ROLE_ADMIN").build());
            logger.info("Created ROLE_ADMIN");
        }
    }

    private void seedAdminUser() {
        if (!userRepository.existsByUsername("admin")) {
            Role adminRole = roleRepository.findByName("ROLE_ADMIN")
                    .orElseThrow(() -> new RuntimeException("ROLE_ADMIN not found"));
            
            Role userRole = roleRepository.findByName("ROLE_USER")
                    .orElseThrow(() -> new RuntimeException("ROLE_USER not found"));

            Set<Role> roles = new HashSet<>();
            roles.add(adminRole);
            roles.add(userRole); // Admin is also a user

            User admin = User.builder()
                    .username("admin")
                    .email("admin@securestorage.com")
                    .passwordHash(passwordEncoder.encode("Admin@123"))
                    .roles(roles)
                    .status("ACTIVE")
                    .build();

            User savedAdmin = userRepository.save(admin);
            keyManagementService.initializeUserKeys(savedAdmin);
            
            logger.info("Default administrator account created (admin / Admin@123)");
        }
    }
}
