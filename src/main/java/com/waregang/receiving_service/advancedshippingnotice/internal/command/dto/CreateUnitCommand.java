package com.waregang.receiving_service.advancedshippingnotice.internal.command.dto;

import org.jspecify.annotations.Nullable;

public record CreateUnitCommand(
        String type,
        String lpn,
        @Nullable String parentLpn
) {}
