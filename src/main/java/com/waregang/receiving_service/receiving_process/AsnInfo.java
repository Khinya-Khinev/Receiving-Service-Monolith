package com.waregang.receiving_service.receiving_process;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;

import java.util.UUID;

public record AsnInfo(
        UUID id,
        String warehouseId,
        ReceivingMode receivingMode,
        String asnNumber
) {}
