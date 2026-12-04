package com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.criteria;

import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;

public record GoodsReceiptSearchCriteria(
        String warehouseId,
        GoodsReceiptStatus status
) {
}
