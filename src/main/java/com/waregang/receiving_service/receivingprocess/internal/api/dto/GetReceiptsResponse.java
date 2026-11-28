package com.waregang.receiving_service.receivingprocess.internal.api.dto;

import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptDto;

import java.util.List;

public record GetReceiptsResponse(
        List<GoodsReceiptDto> receipts
) {
}
