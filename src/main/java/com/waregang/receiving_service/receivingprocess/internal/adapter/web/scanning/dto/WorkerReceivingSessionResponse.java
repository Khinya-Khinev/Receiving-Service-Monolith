package com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public record WorkerReceivingSessionResponse(
        UUID id,
        UUID workerId,
        UUID receiptId,
        UUID asnId,
        WorkerReceivingSessionStatus status,
        ReceivingMode receivingMode,
        @Nullable String currentUnitLpnPath,
        @Nullable UUID currentUnitId
) {}
