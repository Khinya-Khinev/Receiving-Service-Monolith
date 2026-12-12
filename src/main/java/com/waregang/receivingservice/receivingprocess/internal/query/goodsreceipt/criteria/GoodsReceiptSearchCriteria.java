package com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria;

import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;

public record GoodsReceiptSearchCriteria(
        String warehouseId,
        GoodsReceiptStatus status
) {
}
