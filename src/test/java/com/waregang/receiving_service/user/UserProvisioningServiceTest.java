package com.waregang.receiving_service.user;

import com.waregang.receiving_service.user.internal.application.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserProvisioningServiceTest {

    private static final String NICKNAME = "Admin";
    private static final String EMAIL = "admin@warehouse.com";
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String PASSWORD = "admin-password";

    @Mock private UserService userService;

    @InjectMocks private UserProvisioningService userProvisioningService;

    @Test
    void registerAdminIfAbsent_whenUserCreated_delegatesAndReturnsTrue() {
        when(userService.registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD)).thenReturn(true);

        boolean result = userProvisioningService.registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD);

        assertThat(result).isTrue();
        verify(userService).registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD);
    }

    @Test
    void registerAdminIfAbsent_whenUserExists_delegatesAndReturnsFalse() {
        when(userService.registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD)).thenReturn(false);

        boolean result = userProvisioningService.registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD);

        assertThat(result).isFalse();
        verify(userService).registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD);
    }
}
