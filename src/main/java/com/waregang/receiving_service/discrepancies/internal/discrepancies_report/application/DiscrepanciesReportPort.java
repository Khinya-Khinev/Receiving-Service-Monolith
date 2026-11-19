package com.waregang.receiving_service.discrepancies.internal.discrepancies_report.application;

public interface DiscrepanciesReportPort {
    void sendReport(DiscrepanciesReport report);
}
