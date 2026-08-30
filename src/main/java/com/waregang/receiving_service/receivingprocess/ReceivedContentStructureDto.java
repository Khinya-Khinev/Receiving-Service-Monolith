package com.waregang.receiving_service.receivingprocess;

public record ReceivedContentStructureDto(
        String containerLpn,
        String sku,
        Long quantity
) {}
