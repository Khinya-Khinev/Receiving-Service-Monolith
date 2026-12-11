package com.waregang.receivingservice.advancedshippingnotice.internal.command.dto;

public record CreateContentCommand(
        String parentLpn,
        String sku,
        Long quantity
) {}
