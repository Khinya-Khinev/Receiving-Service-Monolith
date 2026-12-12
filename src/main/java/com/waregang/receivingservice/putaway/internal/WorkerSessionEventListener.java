package com.waregang.receivingservice.putaway.internal;

import com.waregang.receivingservice.putaway.internal.application.InventoryIntegrationService;
import com.waregang.receivingservice.receivingprocess.event.WorkerSessionClosedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor
@Component
public class WorkerSessionEventListener {
    private final InventoryIntegrationService inventoryIntegrationService;

    @ApplicationModuleListener
    public void onWorkerSessionClosedEvent(WorkerSessionClosedEvent event) {
        inventoryIntegrationService.submitForPutAway(event);
    }
}
