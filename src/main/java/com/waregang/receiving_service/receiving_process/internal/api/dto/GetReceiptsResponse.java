package com.waregang.receiving_service.receiving_process.internal.api.dto;

import com.waregang.receiving_service.receiving_process.internal.domain.GoodsReceiptDto;

import java.util.List;

public record GetReceiptsResponse(
        List<GoodsReceiptDto> receipts
) {
}
