package com.waregang.receiving_service.discrepanciesreport.internal.application;

public interface DiscrepanciesReportPort {
    void sendReport(DiscrepanciesReport report);
}
