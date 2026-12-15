package com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto;

import java.util.UUID;

public record CloseReceivingCommand(
        UUID receiptId,
        UUID managerId,
        String managerWarehouseId
) {
}
