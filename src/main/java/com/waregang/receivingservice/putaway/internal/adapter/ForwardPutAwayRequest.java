package com.waregang.receivingservice.putaway.internal.adapter;

import com.waregang.receivingservice.putaway.ReceivedUnitDto;

import java.util.List;
import java.util.UUID;

public record ForwardPutAwayRequest(
        UUID workerSessionId,
        String timestamp,
        List<ReceivedUnitDto> receivedUnits
) {}
