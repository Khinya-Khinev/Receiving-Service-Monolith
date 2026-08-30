package com.waregang.receiving_service.putaway;

public record ReceivedContentDto(
        String containerLpn,
        String sku,
        Long quantity
) {}
