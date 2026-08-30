package com.waregang.receiving_service.discrepanciesreport.internal.application;

public record DiscrepancyLine(
        String sku,
        long expected,
        long actual,
        DiscrepancyType type
) {
}
