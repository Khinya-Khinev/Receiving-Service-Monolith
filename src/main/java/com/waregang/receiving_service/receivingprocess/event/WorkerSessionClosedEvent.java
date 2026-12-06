package com.waregang.receiving_service.receivingprocess.event;

import java.util.UUID;

public record WorkerSessionClosedEvent(
        UUID workerSessionId
) {}
