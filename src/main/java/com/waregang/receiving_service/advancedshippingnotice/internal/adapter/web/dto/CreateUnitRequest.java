package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receiving_service.advancedshippingnotice.internal.command.dto.CreateUnitCommand;
import jakarta.validation.constraints.NotBlank;
import org.jspecify.annotations.Nullable;

public record CreateUnitRequest(
        @NotBlank
        String type,

        @NotBlank
        String lpn,

        @Nullable
        String parentLpn
) {
    public CreateUnitCommand toCommand() {
        return new CreateUnitCommand(type, lpn, parentLpn);
    }
}
