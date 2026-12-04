package com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto;

import com.waregang.receiving_service.security.UserPrincipal;

import java.util.UUID;

public record JoinReceivingCommand(
        UserPrincipal worker,
        UUID receiptId
) {
}
