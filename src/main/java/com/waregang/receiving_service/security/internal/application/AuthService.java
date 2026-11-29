package com.waregang.receiving_service.security.internal.application;

import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receiving_service.security.internal.domain.Credentials;
import lombok.RequiredArgsConstructor;

import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Slf4j

@RequiredArgsConstructor

@Service
@Validated
public class AuthService {
    private final AuthenticationManager authManager;

    @Transactional
    public UserPrincipal authenticate(AuthenticationRequest request) {
        log.debug("Attempting to authenticate user: {}", request.email());

        var token = new UsernamePasswordAuthenticationToken(request.email(), request.password());
        Authentication authentication;

        try {
             authentication = authManager.authenticate(token);
        } catch (AuthenticationException e) {
            log.debug("Authentication failed for user: {}. Reason: {}", request.email(), e.getMessage());
            throw e;
        }

        Credentials credentials = (Credentials) authentication.getPrincipal();
        log.debug("User authenticated successfully: {}", credentials.getEmail());

        return new UserPrincipal(
                credentials.getId(),
                credentials.getEmail(),
                credentials.getWarehouseId(),
                Set.copyOf(credentials.getAuthorities())
        );

    }

}
