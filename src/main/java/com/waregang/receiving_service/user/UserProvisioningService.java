package com.waregang.receiving_service.user;

import com.waregang.receiving_service.user.internal.application.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
@Profile("dev")
public class UserProvisioningService {
    private final UserService userService;

    public boolean registerAdminIfAbsent(String nickname, String email, String warehouseId, String rawPassword) {
        return userService.registerAdminIfAbsent(nickname, email, warehouseId, rawPassword);
    }
}
