package com.waregang.receiving_service.discrepanciesreport.internal;

import com.waregang.receiving_service.discrepanciesreport.internal.application.DiscrepanciesReportService;
import com.waregang.receiving_service.receivingprocess.event.ClosedGoodsReceiptEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@RequiredArgsConstructor

@Component
public class GoodsReceiptEventListener {
    private final DiscrepanciesReportService reportService;

    @ApplicationModuleListener
    public void onGoodsReceiptClosedEvent(ClosedGoodsReceiptEvent event) {
        reportService.processClosedEvent(event);
    }
}
