package com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import org.jspecify.annotations.Nullable;

public record AsnUnitSearchCriteria(
        @Nullable HandlingUnitType type,
        @Nullable String parentLpn
) {}
