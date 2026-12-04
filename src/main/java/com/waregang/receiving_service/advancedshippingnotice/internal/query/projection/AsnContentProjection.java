package com.waregang.receiving_service.advancedshippingnotice.internal.query.projection;

public record AsnContentProjection(
        String parentLpn,
        String sku,
        Long quantity
) {}
