package com.waregang.receiving_service.advancedshippingnotice.internal.api.dto;

import java.util.List;

public record GetAsnsResponse(
        List<AsnResponse> asns
) {
}