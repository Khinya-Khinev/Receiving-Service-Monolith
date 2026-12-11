package com.waregang.receivingservice.putaway;

public record ReceivedContentDto(
        String containerLpn,
        String sku,
        Long quantity
) {}
