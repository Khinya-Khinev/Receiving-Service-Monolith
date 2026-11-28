package com.waregang.receiving_service.discrepancies.internal.discrepancies_report.adapter;

import com.waregang.receiving_service.discrepancies.internal.discrepancies_report.application.DiscrepanciesReport;
import com.waregang.receiving_service.discrepancies.internal.discrepancies_report.application.DiscrepanciesReportPort;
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
