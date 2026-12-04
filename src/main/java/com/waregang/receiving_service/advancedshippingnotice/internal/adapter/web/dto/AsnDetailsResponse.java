package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnDetailsProjection;

import java.util.List;

public record AsnDetailsResponse(
        List<AsnUnitResponse> units,
        List<AsnContentResponse> contents
) {
    public static AsnDetailsResponse from(AsnDetailsProjection projection) {
        return new AsnDetailsResponse(
                projection.units().stream().map(AsnUnitResponse::from).toList(),
                projection.contents().stream().map(AsnContentResponse::from).toList()
        );
    }
}
