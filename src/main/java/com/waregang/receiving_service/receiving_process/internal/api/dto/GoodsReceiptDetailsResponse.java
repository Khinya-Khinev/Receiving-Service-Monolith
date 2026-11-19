package com.waregang.receiving_service.receiving_process.internal.api.dto;

import java.util.List;

public record GoodsReceiptDetailsResponse(
        List<ReceivedUnitDto> units,
        List<ReceivedContentDto> contents
) {}
