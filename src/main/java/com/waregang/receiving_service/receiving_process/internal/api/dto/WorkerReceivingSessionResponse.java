package com.waregang.receiving_service.receiving_process.internal.api.dto;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receiving_process.internal.domain.model.WorkerReceivingSessionStatus;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public record WorkerReceivingSessionResponse(
        UUID id,
        UUID workerId,
        UUID receiptId,
        UUID inboundDeliveryId,
        WorkerReceivingSessionStatus status,
        ReceivingMode receivingMode,
        @Nullable String currentUnitLpnPath,
        @Nullable UUID currentUnitId
) {}
