package com.waregang.receivingservice.advancedshippingnotice.internal.query.projection;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public record AsnUnitProjection(
        UUID id,
        HandlingUnitType type,
        String lpn,
        @Nullable String parentLpn
) {}
