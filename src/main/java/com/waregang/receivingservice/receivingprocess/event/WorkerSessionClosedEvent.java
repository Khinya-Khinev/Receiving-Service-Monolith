package com.waregang.receivingservice.receivingprocess.event;

import java.time.Instant;
import java.util.UUID;

public record WorkerSessionClosedEvent(
        UUID workerSessionId,
        Instant completedAt
) {
    public WorkerSessionClosedEvent(UUID workerSessionId) {
        this(workerSessionId, Instant.now());
    }
}
