package com.waregang.receiving_service.user;

import com.waregang.receiving_service.user.internal.application.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
public class UserProvisioningService {
    private final UserService userService;

    /**
     * Creates an admin user and corresponding credentials if no user with the given email exists.
     */
    public boolean registerAdminIfAbsent(String nickname, String email, String warehouseId, String rawPassword) {
        return userService.registerAdminIfAbsent(nickname, email, warehouseId, rawPassword);
    }
}
