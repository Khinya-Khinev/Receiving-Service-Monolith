package com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto;

import com.waregang.receiving_service.advanced_shipping_notice.internal.api.validation.ValidAsnRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

@ValidAsnRequest
public record CreateAsnRequest(
        @NotBlank
        String externalId,

        @NotBlank
        String asnNumber,

        @NotBlank
        String warehouseId,

        @NotBlank
        String vendorName,

        @NotNull
        @Future
        Instant expectedArrivalDate,

        @NotEmpty
        List<@Valid CreateUnitRequest> unitRequests,

        @NotEmpty
        List<@Valid CreateContentRequest> contents
) {}