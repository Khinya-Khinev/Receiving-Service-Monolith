package com.waregang.receiving_service.discrepanciesreport.internal.application;

import com.waregang.receiving_service.discrepanciesreport.internal.model.DiscrepanciesReport;

public interface DiscrepanciesReportPort {
    void sendReport(DiscrepanciesReport report);
}
