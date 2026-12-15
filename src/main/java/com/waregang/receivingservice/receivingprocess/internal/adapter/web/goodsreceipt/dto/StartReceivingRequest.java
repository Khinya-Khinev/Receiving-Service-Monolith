package com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import com.waregang.receivingservice.common.model.ReceivingMode;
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
