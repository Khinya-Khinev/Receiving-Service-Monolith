package com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto;

import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeStatus;

import java.time.Instant;

public record AsnFilters(
        Instant fromDate,
        Instant toDate,
        AdvancedShippingNoticeStatus status,
        String vendorName
) {
}