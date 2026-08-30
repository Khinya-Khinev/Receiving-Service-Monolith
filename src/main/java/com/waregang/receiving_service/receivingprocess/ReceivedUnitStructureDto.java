package com.waregang.receiving_service.receivingprocess;

import java.util.List;

public record ReceivedUnitStructureDto(
        String lpn,
        List<ReceivedUnitStructureDto> childUnits,
        List<ReceivedContentStructureDto> contents
) {}
