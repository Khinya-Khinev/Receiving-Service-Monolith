package com.waregang.receiving_service.receiving_process;

public record ReceivedContentStructureDto(
        String containerLpn,
        String sku,
        Long quantity
) {}
