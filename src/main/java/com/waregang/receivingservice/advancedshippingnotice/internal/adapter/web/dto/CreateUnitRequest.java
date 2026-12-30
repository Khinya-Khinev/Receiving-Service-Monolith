package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto;

import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateUnitCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

public record CreateUnitRequest(
        @NotBlank
        @Pattern(regexp = "DEFAULT|PALLET|BOX", message = "type must be one of: DEFAULT, PALLET, BOX")
        String type,

        @NotBlank
        @Size(max = 255)
        @Pattern(regexp = "^[^/]+$", message = "lpn must not contain '/'")
        String lpn,

        @Nullable
        @Size(max = 255)
        @Pattern(regexp = "^[^/]*$", message = "parentLpn must not contain '/'")
        String parentLpn
) {
    public CreateUnitCommand toCommand() {
        return new CreateUnitCommand(type, lpn, parentLpn);
    }
}
