package com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto;

import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeStatus;

import java.time.LocalDateTime;

public record AsnFilters(
        LocalDateTime fromDate,
        LocalDateTime toDate,
        AdvancedShippingNoticeStatus status,
        String vendorName
) {
}