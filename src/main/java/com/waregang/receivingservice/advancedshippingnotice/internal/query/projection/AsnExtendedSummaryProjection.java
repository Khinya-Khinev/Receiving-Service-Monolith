package com.waregang.receivingservice.advancedshippingnotice.internal.query.projection;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

public record AsnExtendedSummaryProjection(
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
) {}
