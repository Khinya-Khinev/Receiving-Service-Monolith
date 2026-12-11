package com.waregang.receivingservice.putaway.internal;

import com.waregang.receivingservice.putaway.internal.adapter.ForwardPutAwayRequest;

public interface ExternalInventoryPutAwayPort {
    void forwardForPutAway(ForwardPutAwayRequest dto);
}
