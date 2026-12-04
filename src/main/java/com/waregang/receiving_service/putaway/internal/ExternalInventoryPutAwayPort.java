package com.waregang.receiving_service.putaway.internal;

import com.waregang.receiving_service.putaway.internal.adapter.ForwardPutAwayRequest;

public interface ExternalInventoryPutAwayPort {
    void forwardForPutAway(ForwardPutAwayRequest dto);
}
