package com.waregang.receiving_service.receivingprocess.internal.api.dto;

import java.util.UUID;

public record JoinReceivingResponse(
        UUID workerSessionId
) {}
