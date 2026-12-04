package com.waregang.receiving_service.advancedshippingnotice.internal.query.projection;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitType;
import org.jspecify.annotations.Nullable;

public record AsnUnitProjection(
        HandlingUnitType type,
        String lpn,
        @Nullable String parentLpn
) {}
