package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import org.jspecify.annotations.Nullable;

public record AsnUnitResponse(
        HandlingUnitType type,
        String lpn,
        @Nullable String parentLpn
) {
    public static AsnUnitResponse from(AsnUnitProjection projection) {
        return new AsnUnitResponse(
                projection.type(),
                projection.lpn(),
                projection.parentLpn()
        );
    }
}
