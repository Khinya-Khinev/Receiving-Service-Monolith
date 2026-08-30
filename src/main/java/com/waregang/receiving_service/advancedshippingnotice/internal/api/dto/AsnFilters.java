package com.waregang.receiving_service.advancedshippingnotice.internal.api.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.model.AdvancedShippingNoticeStatus;

import java.time.Instant;

public record AsnFilters(
        Instant fromDate,
        Instant toDate,
        AdvancedShippingNoticeStatus status,
        String vendorName
) {
}