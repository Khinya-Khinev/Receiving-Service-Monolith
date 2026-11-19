package com.waregang.receiving_service.putaway.internal.application;

import com.waregang.receiving_service.putaway.internal.infrastrusture.ForwardPutAwayRequest;

public interface InventoryPutAwayPort {
    void forwardForPutAway(ForwardPutAwayRequest dto);
}
