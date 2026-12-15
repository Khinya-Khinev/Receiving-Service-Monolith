package com.waregang.receivingservice.receivingprocess.dto;

import com.waregang.receivingservice.common.model.ReceivingMode;

import java.util.UUID;

public record AsnInfo(
        UUID id,
        String warehouseId,
        ReceivingMode receivingMode,
        String asnNumber
) {}
