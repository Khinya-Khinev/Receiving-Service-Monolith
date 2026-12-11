package com.waregang.receivingservice.receivingprocess.dto;

public record ReceivedContentStructureDto(
        String containerLpn,
        String sku,
        Long quantity
) {}
