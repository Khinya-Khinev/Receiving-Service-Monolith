package com.waregang.receiving_service.security.internal.application;

import com.waregang.receiving_service.common.internal.infrastructure.DatabaseExceptionTranslator;
import com.waregang.receiving_service.security.internal.api.dto.AuthenticationRequest;
import com.waregang.receiving_service.security.internal.api.dto.AuthenticationResponse;
import com.waregang.receiving_service.security.internal.exception.TokenExpiredException;
import com.waregang.receiving_service.user.internal.domain.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Slf4j

@RequiredArgsConstructor

@Service
@Validated
public class AuthService {
    // TODO: replace with my interface
    private final UserDetailsService userDetailsService;
    private final AuthenticationManager authManager;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    private final DatabaseExceptionTranslator databaseExceptionTranslator;

    @Transactional
    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        log.debug("Attempting to authenticate user: {}", request.email());
        try {
            Authentication auth = authManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.password())
            );

            User user = (User) auth.getPrincipal();
            log.debug("User authenticated successfully: {}", user.getEmail());

            var accessToken = jwtService.generateAccessToken(user);
            var refreshToken = jwtService.generateRefreshToken(user);

            return new AuthenticationResponse(accessToken, refreshToken);
        } catch (AuthenticationException e) {
            log.debug("Authentication failed for user: {}. Reason: {}", request.email(), e.getMessage());
            throw e;
        }
    }


    @Transactional
    public AuthenticationResponse refresh(String refreshToken) {
        log.debug("Attempting to refresh token");

        String username;
        try {
            username = jwtService.extractUsername(refreshToken);
        } catch (TokenExpiredException e) {
            throw new TokenExpiredException(e.getMessage(), "refresh token expired");
        }

        UserDetails user = userDetailsService.loadUserByUsername(username);

        log.debug("Token refreshed for user: {}", user.getUsername());

        var accessToken = jwtService.generateAccessToken(user);
        var newRefreshToken = jwtService.generateRefreshToken(user);

        return new AuthenticationResponse(accessToken, newRefreshToken);
    }

}
