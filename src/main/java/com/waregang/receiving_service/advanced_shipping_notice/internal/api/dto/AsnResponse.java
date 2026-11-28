package com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto;

import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeStatus;

import java.time.Instant;
import java.util.UUID;

public record AsnResponse(
        UUID id,
        String asnNumber,
        String vendorName,
        AdvancedShippingNoticeStatus status,
        Instant expectedArrivalDate,
        Instant actualArrivalDate
) {
}