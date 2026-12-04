package com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;

import java.util.UUID;

public record StartReceivingCommand(
        String asnNumber,
        String gateNumber,
        ReceivingMode receivingMode,
        UUID managerId,
        String managerWarehouseId
) {
}
