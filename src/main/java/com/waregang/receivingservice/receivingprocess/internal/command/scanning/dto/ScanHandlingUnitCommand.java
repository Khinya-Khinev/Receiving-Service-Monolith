package com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto;

import com.waregang.receivingservice.security.UserPrincipal;

public record ScanHandlingUnitCommand(
        String lpn,
        UserPrincipal worker
) {
}
