package com.waregang.receivingservice.discrepanciesreport.internal;

import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportService;
import com.waregang.receivingservice.receivingprocess.event.ClosedGoodsReceiptEvent;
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
