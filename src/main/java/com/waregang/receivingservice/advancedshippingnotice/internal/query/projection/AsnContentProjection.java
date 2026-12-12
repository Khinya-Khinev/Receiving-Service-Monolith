package com.waregang.receivingservice.advancedshippingnotice.internal.query.projection;

public record AsnContentProjection(
        String parentLpn,
        String sku,
        Long quantity
) {}
