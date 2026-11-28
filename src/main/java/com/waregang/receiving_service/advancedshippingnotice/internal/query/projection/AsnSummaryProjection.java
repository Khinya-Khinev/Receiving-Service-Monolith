package com.waregang.receiving_service.advancedshippingnotice.internal.query.projection;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;

import java.time.Instant;
import java.util.UUID;

public record AsnSummaryProjection(
        UUID id,
        String asnNumber,
        String vendorName,
        AdvancedShippingNoticeStatus status,
        Instant expectedArrivalDate,
        Instant actualArrivalDate
) {}
