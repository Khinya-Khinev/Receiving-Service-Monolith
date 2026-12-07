package com.waregang.receiving_service.putaway.internal;

import com.waregang.receiving_service.putaway.internal.application.InventoryIntegrationService;
import com.waregang.receiving_service.receivingprocess.event.WorkerSessionClosedEvent;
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
