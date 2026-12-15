package com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection;

public record ReceivedTotalsProjection(
        long receivedHandlingUnits,
        long receivedQty
) {
}
