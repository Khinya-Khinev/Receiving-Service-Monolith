package com.waregang.receiving_service.receivingprocess.internal.api.dto;

public record LpnInAsnResponse(
        String lpn,
        boolean isInAsn
) {}
