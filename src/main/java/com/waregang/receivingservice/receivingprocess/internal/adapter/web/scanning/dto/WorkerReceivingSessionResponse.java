package com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto;

import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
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
