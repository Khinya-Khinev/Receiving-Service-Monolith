package com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;

import java.util.UUID;

public record GoodsReceiptSummaryProjection(
        UUID id,
        GoodsReceiptStatus status,
        String warehouseId,
        String gateNumber,
        UUID managerId,
        ReceivingMode receivingMode,
        UUID asnId
) {
}
