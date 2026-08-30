package com.waregang.receiving_service.receivingprocess;

import java.util.UUID;

public record WorkerSessionClosedEvent(
        UUID workerSessionId
) {}
