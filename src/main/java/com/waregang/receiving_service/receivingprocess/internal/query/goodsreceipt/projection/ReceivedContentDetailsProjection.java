package com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection;

public record ReceivedContentDetailsProjection(
        String containerLpn,
        String sku,
        Long quantity
) {
}
