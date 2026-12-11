package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnExtendedSummaryProjection;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

public record AsnSummaryResponse(
        UUID id,
        String asnNumber,
        String vendorName,
        AdvancedShippingNoticeStatus status,
        Instant expectedArrivalDate,
        @Nullable Instant actualArrivalDate,
        long totalHandlingUnits,
        long receivedHandlingUnits,
        long totalQty,
        long receivedQty
) {
    public static AsnSummaryResponse from(AsnExtendedSummaryProjection projection) {
        return new AsnSummaryResponse(
                projection.id(),
                projection.asnNumber(),
                projection.vendorName(),
                projection.status(),
                projection.expectedArrivalDate(),
                projection.actualArrivalDate(),
                projection.totalHandlingUnits(),
                projection.receivedHandlingUnits(),
                projection.totalQty(),
                projection.receivedQty()
        );
    }
}
