package com.waregang.receivingservice.putaway.internal.adapter;

import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class StubExternalInventoryPutAwayAdapter implements ExternalInventoryPutAwayPort {

    @Override
    public void forwardForPutAway(ForwardPutAwayRequest request) {
        String message = "[StubEvent] Inventory put-away forwarded | workerSessionId=%s | receivedUnits=%s"
                .formatted(request.workerSessionId(), request.receivedUnits());
        log.info(message);
    }
}
