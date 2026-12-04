package com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection;

import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;

import java.util.UUID;

public record WorkerSessionValidationProjection(
        UUID asnId,
        WorkerReceivingSessionStatus status
) {
}
