package com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto;

import com.waregang.receivingservice.security.UserPrincipal;

import java.util.UUID;

public record JoinReceivingCommand(
        UserPrincipal worker,
        UUID receiptId
) {
}
