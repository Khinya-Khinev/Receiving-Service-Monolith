package com.waregang.receivingservice.receivingprocess.event;

import com.waregang.receivingservice.common.ReceivingMode;

import java.util.UUID;

public record OpenedGoodsReceiptEvent(
        UUID receiptId,
        String asnNumber,
        String gateNumber,
        String warehouseId,
        ReceivingMode mode
) {}
