package com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto;

public record SkuInAsnResponse(
        String sku,
        boolean isInAsn
) {}
