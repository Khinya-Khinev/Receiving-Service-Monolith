package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnContentProjection;

public record AsnContentResponse(
        String parentLpn,
        String sku,
        Long quantity
) {
    public static AsnContentResponse from(AsnContentProjection projection) {
        return new AsnContentResponse(
                projection.parentLpn(),
                projection.sku(),
                projection.quantity()
        );
    }
}
