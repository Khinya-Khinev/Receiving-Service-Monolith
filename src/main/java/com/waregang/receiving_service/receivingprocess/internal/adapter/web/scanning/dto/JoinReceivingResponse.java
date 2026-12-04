package com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto;

import java.util.UUID;

public record JoinReceivingResponse(
        UUID workerSessionId
) {}
