package com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record StartReceivingRequest(
        @NotBlank
        String asnNumber,

        @NotBlank
        String gateNumber,

        @NotNull
        ReceivingMode receivingMode
) {
}
