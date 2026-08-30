package com.waregang.receiving_service.advancedshippingnotice.internal.api.dto;

import java.util.List;

public record AsnDetailsResponse(
        List<CreateUnitRequest> units,
        List<CreateContentRequest> contents
) {}
