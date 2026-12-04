package com.waregang.receiving_service.advancedshippingnotice.internal.command.dto;

public record CreateContentCommand(
        String parentLpn,
        String sku,
        Long quantity
) {}
