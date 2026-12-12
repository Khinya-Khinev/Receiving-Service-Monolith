package com.waregang.receivingservice.receivingprocess.event;

import java.util.UUID;

public record WorkerSessionClosedEvent(
        UUID workerSessionId
) {}
