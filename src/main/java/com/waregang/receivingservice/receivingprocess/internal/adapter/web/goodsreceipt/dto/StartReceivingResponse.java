package com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import com.waregang.receivingservice.common.model.ReceivingMode;
import jakarta.validation.constraints.NotBlank;

import java.util.UUID;

public record StartReceivingResponse(
        @NotBlank
        UUID receiptId,

        @NotBlank
        ReceivingMode mode
) {}
