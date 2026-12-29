package com.waregang.receivingservice.security;

import com.waregang.receivingservice.security.internal.domain.Credentials;
import com.waregang.receivingservice.security.internal.domain.CredentialsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityServiceAdapterTest {

    private static final String EMAIL = "worker@warehouse.com";
    private static final String RAW_PASSWORD = "raw-password";
    private static final String ENCODED_PASSWORD = "$2a$10$encodedPassword";
    private static final String WAREHOUSE_ID = "WH-001";

    @Mock private CredentialsRepository credentialsRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks private SecurityServiceAdapter securityServiceAdapter;

    @Test
    void registerCredentials_validInput_encodesPasswordAndSavesCredentials() {
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);

        securityServiceAdapter.registerCredentials(EMAIL, RAW_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));

        ArgumentCaptor<Credentials> captor = ArgumentCaptor.forClass(Credentials.class);
        verify(credentialsRepository).save(captor.capture());
        assertThat(captor.getValue())
                .returns(EMAIL, Credentials::getEmail)
                .returns(ENCODED_PASSWORD, Credentials::getPassword)
                .returns(WAREHOUSE_ID, Credentials::getWarehouseId)
                .satisfies(c -> assertThat(c.getAuthorities())
                        .containsExactly(new SimpleGrantedAuthority("WORKER")));
    }

    @Test
    void registerCredentials_explicitUserIdAndMixedCaseEmail_preservesIdAndNormalizesEmail() {
        UUID userId = UUID.randomUUID();
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);

        securityServiceAdapter.registerCredentials(
                userId, "  Worker@Warehouse.COM  ", RAW_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));

        ArgumentCaptor<Credentials> captor = ArgumentCaptor.forClass(Credentials.class);
        verify(credentialsRepository).save(captor.capture());
        assertThat(captor.getValue())
                .returns(userId, Credentials::getId)
                .returns(EMAIL, Credentials::getEmail);
    }

    @Test
    void registerCredentials_blankPasswordOrEmptyAuthorities_throwsIllegalArgumentException() {
        UUID userId = UUID.randomUUID();
        assertThatThrownBy(() -> securityServiceAdapter.registerCredentials(
                userId, EMAIL, "   ", WAREHOUSE_ID, List.of(Authority.WORKER)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> securityServiceAdapter.registerCredentials(
                userId, EMAIL, RAW_PASSWORD, WAREHOUSE_ID, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
