package com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto;

public record LpnInAsnResponse(
        String lpn,
        boolean isInAsn
) {}
