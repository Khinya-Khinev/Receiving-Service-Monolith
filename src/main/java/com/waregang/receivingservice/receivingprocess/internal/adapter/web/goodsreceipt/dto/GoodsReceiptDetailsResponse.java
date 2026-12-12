package com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import java.util.List;

public record GoodsReceiptDetailsResponse(
        List<ReceivedUnitDto> units,
        List<ReceivedContentDto> contents
) {}
