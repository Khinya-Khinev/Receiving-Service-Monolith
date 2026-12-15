package com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection;

import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public record WorkerSessionProjection(
        UUID id,
        UUID workerId,
        UUID receiptId,
        UUID asnId,
        WorkerReceivingSessionStatus status,
        ReceivingMode receivingMode,
        @Nullable String currentUnitLpnPath,
        @Nullable UUID currentUnitId
) {
}
