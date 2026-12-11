package com.waregang.receivingservice.discrepanciesreport.internal.model;

public record DiscrepancyLine(
        String sku,
        long expected,
        long actual,
        DiscrepancyType type
) {
}
