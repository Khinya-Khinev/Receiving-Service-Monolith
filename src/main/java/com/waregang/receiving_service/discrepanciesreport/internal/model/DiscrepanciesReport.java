package com.waregang.receiving_service.discrepanciesreport.internal.model;

import java.util.List;
import java.util.UUID;

public record DiscrepanciesReport(
        UUID inboundDeliveryId,
        UUID goodsReceiptId,
        List<DiscrepancyLine> discrepancyLines
) {}
