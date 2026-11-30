package com.waregang.receiving_service.security.application;

import com.waregang.receiving_service.security.Authority;
import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receiving_service.security.internal.application.AuthService;
import com.waregang.receiving_service.security.internal.domain.Credentials;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String EMAIL = "manager@warehouse.com";
    private static final String RAW_PASSWORD = "secret";
    private static final String ENCODED_PASSWORD = "$2a$10$encodedPassword";
    private static final String WAREHOUSE_ID = "WH-001";

    @Mock private AuthenticationManager authManager;

    @InjectMocks private AuthService authService;

    @Test
    void authenticate_validCredentials_returnsUserPrincipal() {
        AuthenticationRequest request = new AuthenticationRequest(EMAIL, RAW_PASSWORD);
        Credentials credentials = Credentials.register(
                EMAIL,
                ENCODED_PASSWORD,
                WAREHOUSE_ID,
                List.of(Authority.MANAGER, Authority.WORKER)
        );
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                credentials,
                null,
                credentials.getAuthorities()
        );
        when(authManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(authentication);

        UserPrincipal principal = authService.authenticate(request);

        assertThat(principal)
                .returns(credentials.getId(), UserPrincipal::id)
                .returns(EMAIL, UserPrincipal::username)
                .returns(WAREHOUSE_ID, UserPrincipal::warehouseId)
                .satisfies(p -> assertThat(p.authorities()).containsExactlyInAnyOrder(
                        new SimpleGrantedAuthority("MANAGER"),
                        new SimpleGrantedAuthority("WORKER")
                ));
        verify(authManager).authenticate(new UsernamePasswordAuthenticationToken(EMAIL, RAW_PASSWORD));
    }

    @Test
    void authenticate_invalidCredentials_rethrowsAuthenticationException() {
        AuthenticationRequest request = new AuthenticationRequest(EMAIL, "wrong-password");
        when(authManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.authenticate(request))
                .isInstanceOf(BadCredentialsException.class);
    }
}
