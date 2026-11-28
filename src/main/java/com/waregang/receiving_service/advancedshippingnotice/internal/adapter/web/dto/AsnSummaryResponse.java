package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;

import java.time.Instant;
import java.util.UUID;

public record AsnSummaryResponse(
        UUID id,
        String asnNumber,
        String vendorName,
        AdvancedShippingNoticeStatus status,
        Instant expectedArrivalDate,
        Instant actualArrivalDate
) {
    public static AsnSummaryResponse from(AsnSummaryProjection projection) {
        return new AsnSummaryResponse(
                projection.id(),
                projection.asnNumber(),
                projection.vendorName(),
                projection.status(),
                projection.expectedArrivalDate(),
                projection.actualArrivalDate()
        );
    }
}
