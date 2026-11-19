package com.waregang.receiving_service.discrepancies.internal.discrepancies_report.application;

public record DiscrepancyLine(
        String sku,
        long expected,
        long actual,
        DiscrepancyType type
) {
}
