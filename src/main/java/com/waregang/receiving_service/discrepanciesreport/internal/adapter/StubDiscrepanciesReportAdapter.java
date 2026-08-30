package com.waregang.receiving_service.discrepanciesreport.internal.adapter;

import com.waregang.receiving_service.discrepanciesreport.internal.application.DiscrepanciesReport;
import com.waregang.receiving_service.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class StubDiscrepanciesReportAdapter implements DiscrepanciesReportPort {

    @Override
    public void sendReport(DiscrepanciesReport report) {
        String message = "[StubEvent] Discrepancies report published | inboundDeliveryId=%s | report=%s"
                .formatted(report.inboundDeliveryId(), report);
        log.info(message);
    }
}
