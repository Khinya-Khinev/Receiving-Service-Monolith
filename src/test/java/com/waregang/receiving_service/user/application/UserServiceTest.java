package com.waregang.receiving_service.user.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.UserErrorCode;
import com.waregang.receiving_service.common.internal.infrastructure.DatabaseExceptionTranslator;
import com.waregang.receiving_service.security.Authority;
import com.waregang.receiving_service.security.SecurityServiceAdapter;
import com.waregang.receiving_service.test_utils.builders.UserBuilder;
import com.waregang.receiving_service.user.internal.api.dto.RegisterUserRequest;
import com.waregang.receiving_service.user.internal.application.UserService;
import com.waregang.receiving_service.user.internal.domain.User;
import com.waregang.receiving_service.user.internal.infrastructure.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String NICKNAME = "WorkerOne";
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String EMAIL = "worker@warehouse.com";
    private static final String PASSWORD = "raw-password";

    @Mock private UserRepository userRepository;
    @Mock private SecurityServiceAdapter securityServiceAdapter;
    @Mock private DatabaseExceptionTranslator databaseExceptionTranslator;

    @InjectMocks private UserService userService;

    @Test
    void registerWorker_validRequest_savesUserAndRegistersWorkerAuthority() {
        RegisterUserRequest request = new RegisterUserRequest(NICKNAME, WAREHOUSE_ID, EMAIL, PASSWORD);

        userService.registerWorker(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());

        assertThat(userCaptor.getValue())
                .returns(NICKNAME, User::getNickname)
                .returns(EMAIL, User::getEmail);
        verify(securityServiceAdapter).registerCredentials(EMAIL, PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));
        verifyNoInteractions(databaseExceptionTranslator);
    }

    @Test
    void registerManager_validRequest_savesUserAndRegistersManagerAndWorkerAuthorities() {
        RegisterUserRequest request = new RegisterUserRequest(NICKNAME, WAREHOUSE_ID, EMAIL, PASSWORD);

        userService.registerManager(request);

        verify(userRepository).saveAndFlush(any(User.class));
        verify(securityServiceAdapter).registerCredentials(
                EMAIL,
                PASSWORD,
                WAREHOUSE_ID,
                List.of(Authority.MANAGER, Authority.WORKER)
        );
        verifyNoInteractions(databaseExceptionTranslator);
    }

    @Test
    void registerWorker_duplicateEmail_translatesExceptionAndDoesNotRegisterCredentials() {
        RegisterUserRequest request = new RegisterUserRequest(NICKNAME, WAREHOUSE_ID, EMAIL, PASSWORD);
        DataIntegrityViolationException dbException = new DataIntegrityViolationException("duplicate email");
        AppException translated = AppException.of(UserErrorCode.USER_ALREADY_EXISTS);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(dbException);
        when(databaseExceptionTranslator.translate(dbException)).thenReturn(translated);

        assertThatThrownBy(() -> userService.registerWorker(request))
                .isSameAs(translated);

        verify(databaseExceptionTranslator).translate(dbException);
        verifyNoInteractions(securityServiceAdapter);
    }

    @Test
    void registerAdminIfAbsent_absentUser_savesUserRegistersAdminAuthoritiesAndReturnsTrue() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        boolean created = userService.registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD);

        assertThat(created).isTrue();
        verify(userRepository).saveAndFlush(any(User.class));
        verify(securityServiceAdapter).registerCredentials(
                EMAIL,
                PASSWORD,
                WAREHOUSE_ID,
                List.of(Authority.ADMIN, Authority.MANAGER, Authority.WORKER)
        );
    }

    @Test
    void registerAdminIfAbsent_existingUser_returnsFalseWithoutSavingOrRegisteringCredentials() {
        User existing = UserBuilder.aUser().withNickname(NICKNAME).withEmail(EMAIL).build();
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(existing));

        boolean created = userService.registerAdminIfAbsent(NICKNAME, EMAIL, WAREHOUSE_ID, PASSWORD);

        assertThat(created).isFalse();
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(securityServiceAdapter);
        verifyNoInteractions(databaseExceptionTranslator);
    }
}
