package com.waregang.receiving_service.receiving_process.internal.domain.event;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;

import java.util.UUID;

public record OpenedGoodsReceiptEvent(
        UUID receiptId,
        String asnNumber,
        String gateNumber,
        String warehouseId,
        ReceivingMode mode
) {}
