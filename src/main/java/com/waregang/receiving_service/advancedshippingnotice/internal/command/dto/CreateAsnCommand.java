package com.waregang.receiving_service.advancedshippingnotice.internal.command.dto;

import java.time.Instant;
import java.util.List;

public record CreateAsnCommand(
        String externalId,
        String asnNumber,
        String warehouseId,
        String vendorName,
        Instant expectedArrivalDate,
        List<CreateUnitCommand> units,
        List<CreateContentCommand> contents
) {}
