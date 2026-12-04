package com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto;

import java.util.UUID;

public record CloseReceivingCommand(
        UUID receiptId,
        UUID managerId
) {
}
