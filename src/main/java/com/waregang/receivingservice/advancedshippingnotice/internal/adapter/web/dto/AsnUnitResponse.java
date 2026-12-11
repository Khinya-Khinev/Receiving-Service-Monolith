package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public record AsnUnitResponse(
        UUID id,
        HandlingUnitType type,
        String lpn,
        @Nullable String parentLpn
) {
    public static AsnUnitResponse from(AsnUnitProjection projection) {
        return new AsnUnitResponse(
                projection.id(),
                projection.type(),
                projection.lpn(),
                projection.parentLpn()
        );
    }
}
