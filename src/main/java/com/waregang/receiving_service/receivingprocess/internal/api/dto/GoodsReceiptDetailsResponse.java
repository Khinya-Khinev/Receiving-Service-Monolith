package com.waregang.receiving_service.receivingprocess.internal.api.dto;

import java.util.List;

public record GoodsReceiptDetailsResponse(
        List<ReceivedUnitDto> units,
        List<ReceivedContentDto> contents
) {}
