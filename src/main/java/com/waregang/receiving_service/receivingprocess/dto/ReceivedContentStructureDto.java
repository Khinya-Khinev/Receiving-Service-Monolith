package com.waregang.receiving_service.receivingprocess.dto;

public record ReceivedContentStructureDto(
        String containerLpn,
        String sku,
        Long quantity
) {}
