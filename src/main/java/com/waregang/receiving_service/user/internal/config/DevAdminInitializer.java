package com.waregang.receiving_service.user.internal.config;

import com.waregang.receiving_service.user.internal.application.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@RequiredArgsConstructor
@Profile("dev")
@Component
public class DevAdminInitializer implements CommandLineRunner {

    private final UserService userService;

    @Override
    public void run(String @NonNull ... args) {
        userService.registerAdminIfAbsent(
                "Admin",
                "user@example.com",
                "0",
                "string"
        );

        log.info(">>>> Created admin <<<<");
        log.info(">>>> Password: string <<<<");
        log.info(">>>> Email: user@example.com <<<<");
    }
}
