package com.waregang.receiving_service.advancedshippingnotice.internal.query.projection;

import java.util.List;

public record AsnDetailsProjection(
        List<AsnUnitProjection> units,
        List<AsnContentProjection> contents
) {}
