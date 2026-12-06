package com.waregang.receiving_service.advancedshippingnotice.internal.query.serachcriteria;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;

import java.time.Instant;

public record AsnSearchCriteria(
        Instant fromDate,
        Instant toDate,
        AdvancedShippingNoticeStatus status,
        String vendorName
) {}
