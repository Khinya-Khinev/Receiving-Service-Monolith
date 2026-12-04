package com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto;

import com.waregang.receiving_service.security.UserPrincipal;

public record ScanHandlingUnitCommand(
        String lpn,
        UserPrincipal worker
) {
}
