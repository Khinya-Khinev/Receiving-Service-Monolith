package com.waregang.receivingservice.security;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import com.waregang.receivingservice.security.internal.domain.Credentials;
import com.waregang.receivingservice.security.internal.domain.CredentialsRepository;
import com.waregang.receivingservice.security.internal.domain.SecurityErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SecurityServiceAdapterTest {

    private static final String EMAIL = "worker@warehouse.com";
    private static final String RAW_PASSWORD = "raw-password";
    private static final String ENCODED_PASSWORD = "$2a$10$encodedPassword";
    private static final String WAREHOUSE_ID = "WH-001";

    @Mock private CredentialsRepository credentialsRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private DatabaseExceptionTranslator databaseExceptionTranslator;

    @InjectMocks private SecurityServiceAdapter securityServiceAdapter;

    @Test
    void registerCredentials_validInput_encodesPasswordAndSavesCredentials() {
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);

        securityServiceAdapter.registerCredentials(EMAIL, RAW_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));

        ArgumentCaptor<Credentials> captor = ArgumentCaptor.forClass(Credentials.class);
        verify(credentialsRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue())
                .returns(EMAIL, Credentials::getEmail)
                .returns(ENCODED_PASSWORD, Credentials::getPassword)
                .returns(WAREHOUSE_ID, Credentials::getWarehouseId)
                .satisfies(c -> assertThat(c.getAuthorities())
                        .containsExactly(new SimpleGrantedAuthority("WORKER")));
        verifyNoInteractions(databaseExceptionTranslator);
    }

    @Test
    void registerCredentials_dataIntegrityViolation_translatesAndThrowsAppException() {
        DataIntegrityViolationException dbException = new DataIntegrityViolationException("duplicate");
        AppException translated = AppException.of(SecurityErrorCode.CREDENTIALS_ALREADY_EXISTS);
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(credentialsRepository.saveAndFlush(any(Credentials.class))).thenThrow(dbException);
        when(databaseExceptionTranslator.translate(dbException)).thenReturn(translated);

        assertThatThrownBy(() -> securityServiceAdapter.registerCredentials(
                EMAIL, RAW_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER)))
                .isSameAs(translated);

        verify(databaseExceptionTranslator).translate(dbException);
    }
}
