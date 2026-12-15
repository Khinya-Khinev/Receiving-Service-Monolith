package com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto;

import com.waregang.receivingservice.common.model.ReceivingMode;

import java.util.UUID;

public record StartReceivingResult(
        UUID receiptId,
        ReceivingMode mode
) {
}
