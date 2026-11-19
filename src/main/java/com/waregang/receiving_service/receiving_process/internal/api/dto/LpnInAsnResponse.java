package com.waregang.receiving_service.receiving_process.internal.api.dto;

public record LpnInAsnResponse(
        String lpn,
        boolean isInAsn
) {}
