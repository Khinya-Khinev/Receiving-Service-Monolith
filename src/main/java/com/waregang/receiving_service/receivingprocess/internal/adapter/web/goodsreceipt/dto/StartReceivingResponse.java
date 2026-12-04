package com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record StartReceivingResponse(
        @NotBlank
        UUID receiptId,

        @NotBlank
        ReceivingMode mode
) {}
