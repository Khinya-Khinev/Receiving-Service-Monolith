package com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection;

import java.util.List;

public record GoodsReceiptDetailsProjection(
        List<ReceivedUnitDetailsProjection> units,
        List<ReceivedContentDetailsProjection> contents
) {
}
