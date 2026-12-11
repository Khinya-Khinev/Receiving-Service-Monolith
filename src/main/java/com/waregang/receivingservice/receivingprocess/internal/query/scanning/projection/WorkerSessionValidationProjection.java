package com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection;

import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;

import java.util.UUID;

public record WorkerSessionValidationProjection(
        UUID asnId,
        WorkerReceivingSessionStatus status
) {
}
