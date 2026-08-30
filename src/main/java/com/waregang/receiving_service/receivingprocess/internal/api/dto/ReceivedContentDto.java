package com.waregang.receiving_service.receivingprocess.internal.api.dto;

public record ReceivedContentDto(
        String parentLpn,
        String sku,
        Long quantity
) {}
