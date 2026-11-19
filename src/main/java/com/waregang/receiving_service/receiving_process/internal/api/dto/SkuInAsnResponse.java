package com.waregang.receiving_service.receiving_process.internal.api.dto;

public record SkuInAsnResponse(
        String sku,
        boolean isInAsn
) {}
