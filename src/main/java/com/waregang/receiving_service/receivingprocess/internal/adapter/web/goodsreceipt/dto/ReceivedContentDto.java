package com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto;

public record ReceivedContentDto(
        String parentLpn,
        String sku,
        Long quantity
) {}
