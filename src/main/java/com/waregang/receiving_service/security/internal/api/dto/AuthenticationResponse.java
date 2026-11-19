package com.waregang.receiving_service.security.internal.api.dto;

public record AuthenticationResponse(
        String accessToken,
        String refreshToken
) {
}
