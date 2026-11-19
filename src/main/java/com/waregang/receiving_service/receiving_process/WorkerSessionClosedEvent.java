package com.waregang.receiving_service.receiving_process;

import java.util.UUID;

public record WorkerSessionClosedEvent(
        UUID workerSessionId
) {}
