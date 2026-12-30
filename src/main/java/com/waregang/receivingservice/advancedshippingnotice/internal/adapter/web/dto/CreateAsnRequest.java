package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.validation.ValidAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

@ValidAsnRequest
public record CreateAsnRequest(
        @NotBlank
        @Size(max = 255)
        String externalId,

        @NotBlank
        @Size(max = 255)
        String asnNumber,

        @NotBlank
        @Size(max = 255)
        String warehouseId,

        @NotBlank
        @Size(max = 255)
        String vendorName,

        @NotNull
        @Future
        Instant expectedArrivalDate,

        @NotEmpty
        List<@NotNull @Valid CreateUnitRequest> unitRequests,

        @NotEmpty
        List<@NotNull @Valid CreateContentRequest> contents
) {
    public CreateAsnCommand toCommand() {
        return new CreateAsnCommand(
                externalId,
                asnNumber,
                warehouseId,
                vendorName,
                expectedArrivalDate,
                unitRequests.stream().map(CreateUnitRequest::toCommand).toList(),
                contents.stream().map(CreateContentRequest::toCommand).toList()
        );
    }
}
