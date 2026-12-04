package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.command.dto.CreateContentCommand;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateContentRequest(
        @NotBlank
        String parentLpn,

        @NotBlank
        String sku,

        @NotNull
        @Min(1)
        Long quantity
) {
    public CreateContentCommand toCommand() {
        return new CreateContentCommand(parentLpn, sku, quantity);
    }
}
