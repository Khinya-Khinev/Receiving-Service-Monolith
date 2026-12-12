package com.waregang.receivingservice.discrepanciesreport.internal.application;

import com.waregang.receivingservice.discrepanciesreport.internal.model.DiscrepanciesReport;

public interface DiscrepanciesReportPort {
    void sendReport(DiscrepanciesReport report);
}
