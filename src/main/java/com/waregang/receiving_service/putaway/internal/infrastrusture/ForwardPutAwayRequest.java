package com.waregang.receiving_service.putaway.internal.infrastrusture;

import com.waregang.receiving_service.putaway.ReceivedUnitDto;

import java.util.List;
import java.util.UUID;

public record ForwardPutAwayRequest(
        UUID workerSessionId,
        String timestamp,
        List<ReceivedUnitDto> receivedUnits
) {}
