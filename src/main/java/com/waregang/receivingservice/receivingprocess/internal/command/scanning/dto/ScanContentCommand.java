package com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto;

import com.waregang.receivingservice.security.UserPrincipal;

public record ScanContentCommand(
        String sku,
        Long quantity,
        UserPrincipal worker
) {
}
