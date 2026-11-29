package com.waregang.receiving_service.security.internal.api.dto;

import java.util.List;
import java.util.UUID;

public record LoginResponse(
        UUID id,
        String email,
        String warehouseId,
        List<String> authorities
) {
}