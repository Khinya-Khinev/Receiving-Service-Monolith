package com.waregang.receiving_service.security.application;

import com.waregang.receiving_service.security.Authority;
import com.waregang.receiving_service.security.internal.application.CredentialsUserDetailsService;
import com.waregang.receiving_service.security.internal.domain.Credentials;
import com.waregang.receiving_service.security.internal.domain.CredentialsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CredentialsUserDetailsServiceTest {

    private static final String EMAIL = "worker@warehouse.com";
    private static final String ENCODED_PASSWORD = "$2a$10$encodedPassword";
    private static final String WAREHOUSE_ID = "WH-001";

    @Mock private CredentialsRepository credentialsRepository;

    @InjectMocks private CredentialsUserDetailsService userDetailsService;

    @Test
    void loadUserByUsername_existingEmail_returnsCredentials() {
        Credentials credentials = Credentials.register(EMAIL, ENCODED_PASSWORD, WAREHOUSE_ID, List.of(Authority.WORKER));
        when(credentialsRepository.findByEmail(EMAIL)).thenReturn(Optional.of(credentials));

        UserDetails result = userDetailsService.loadUserByUsername(EMAIL);

        assertThat(result)
                .isSameAs(credentials)
                .returns(EMAIL, UserDetails::getUsername);
    }

    @Test
    void loadUserByUsername_missingEmail_throwsUsernameNotFoundException() {
        when(credentialsRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userDetailsService.loadUserByUsername(EMAIL))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessageContaining(EMAIL);
    }
}
