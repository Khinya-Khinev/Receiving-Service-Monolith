package com.waregang.receiving_service.receiving_process.internal.domain;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receiving_process.internal.domain.model.GoodsReceiptStatus;

import java.util.UUID;

public record GoodsReceiptDto(
        UUID id,
        GoodsReceiptStatus status,
        String warehouseId,
        String gateNumber,
        UUID managerId,
        ReceivingMode receivingMode,
        UUID asnId
) {}