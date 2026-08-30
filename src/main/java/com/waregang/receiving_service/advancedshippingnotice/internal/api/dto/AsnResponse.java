package com.waregang.receiving_service.advancedshippingnotice.internal.api.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.model.AdvancedShippingNoticeStatus;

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