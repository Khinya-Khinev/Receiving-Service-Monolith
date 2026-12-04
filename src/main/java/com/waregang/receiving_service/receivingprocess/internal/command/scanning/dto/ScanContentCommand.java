package com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto;

import com.waregang.receiving_service.security.UserPrincipal;

public record ScanContentCommand(
        String sku,
        Long quantity,
        UserPrincipal worker
) {
}
