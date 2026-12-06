package com.waregang.receiving_service.receivingprocess.dto;

import java.util.List;

public record ReceivedUnitStructureDto(
        String lpn,
        List<ReceivedUnitStructureDto> childUnits,
        List<ReceivedContentStructureDto> contents
) {}
