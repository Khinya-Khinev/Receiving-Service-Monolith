package com.waregang.receiving_service.receiving_process.internal.api.dto;

import java.util.UUID;

public record JoinReceivingResponse(
        UUID workerSessionId
) {}
