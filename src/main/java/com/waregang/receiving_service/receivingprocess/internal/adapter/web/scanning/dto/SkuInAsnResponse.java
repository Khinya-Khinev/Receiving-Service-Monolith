package com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto;

public record SkuInAsnResponse(
        String sku,
        boolean isInAsn
) {}
