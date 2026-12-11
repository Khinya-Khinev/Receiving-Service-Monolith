package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;

import java.time.Instant;
import java.util.UUID;

public record AsnInfoResponse(
        UUID id,
        String asnNumber,
        String vendorName,
        AdvancedShippingNoticeStatus status,
        Instant expectedArrivalDate,
        Instant actualArrivalDate
) {
    public static AsnInfoResponse from(AsnSummaryProjection projection) {
        return new AsnInfoResponse(
                projection.id(),
                projection.asnNumber(),
                projection.vendorName(),
                projection.status(),
                projection.expectedArrivalDate(),
                projection.actualArrivalDate()
        );
    }
}
