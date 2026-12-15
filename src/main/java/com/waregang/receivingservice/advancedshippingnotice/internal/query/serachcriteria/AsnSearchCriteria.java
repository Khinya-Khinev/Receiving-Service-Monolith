package com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;

import java.time.Instant;

public record AsnSearchCriteria(
        Instant fromDate,
        Instant toDate,
        AdvancedShippingNoticeStatus status,
        String vendorName,
        String warehouseId
) {}
