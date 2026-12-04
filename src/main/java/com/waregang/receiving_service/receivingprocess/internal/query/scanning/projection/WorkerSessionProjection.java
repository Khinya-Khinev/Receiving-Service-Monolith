package com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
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
