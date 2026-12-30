package com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import com.waregang.receivingservice.common.model.ReceivingMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StartReceivingRequest(
        @NotBlank
        @Size(max = 255)
        String asnNumber,

        @NotBlank
        @Size(max = 255)
        String gateNumber,

        @NotNull
        ReceivingMode receivingMode
) {
}
