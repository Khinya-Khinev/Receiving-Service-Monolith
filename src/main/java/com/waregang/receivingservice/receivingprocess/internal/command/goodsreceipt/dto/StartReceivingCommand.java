package com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto;

import com.waregang.receivingservice.common.model.ReceivingMode;

import java.util.UUID;

public record StartReceivingCommand(
        String asnNumber,
        String gateNumber,
        ReceivingMode receivingMode,
        UUID managerId,
        String managerWarehouseId
) {
}
