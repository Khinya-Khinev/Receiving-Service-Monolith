package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateContentCommand;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateContentRequest(
        @NotBlank
        @Size(max = 255)
        @Pattern(regexp = "^[^/]+$", message = "parentLpn must not contain '/'")
        String parentLpn,

        @NotBlank
        @Size(max = 255)
        String sku,

        @NotNull
        @Min(1)
        Long quantity
) {
    public CreateContentCommand toCommand() {
        return new CreateContentCommand(parentLpn, sku, quantity);
    }
}
