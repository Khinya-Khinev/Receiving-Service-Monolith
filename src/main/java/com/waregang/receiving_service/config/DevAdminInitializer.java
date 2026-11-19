package com.waregang.receiving_service.config;

import com.waregang.receiving_service.user.internal.domain.User;
import com.waregang.receiving_service.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;


@Slf4j
@RequiredArgsConstructor

@Profile("dev")

@Component
public class DevAdminInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String @NonNull ... args) {
        if (userRepository.findByEmail("user@example.com").isEmpty()) {
            String encodedPassword = passwordEncoder.encode("string");

            User admin = User.createAdmin(
                    "Admin",
                    "user@example.com",
                    "0",
                    encodedPassword
            );

            userRepository.save(admin);
        }

        log.info(">>>> Created admin <<<<");
        log.info(">>>> Password: string <<<<");
        log.info(">>>> Email: user@example.com <<<<");
    }
}
