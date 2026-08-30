package com.waregang.receiving_service.receivingprocess.internal.api.dto;

public record SkuInAsnResponse(
        String sku,
        boolean isInAsn
) {}
