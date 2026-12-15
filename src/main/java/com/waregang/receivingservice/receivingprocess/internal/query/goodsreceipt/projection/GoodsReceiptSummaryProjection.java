package com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection;

import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;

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
