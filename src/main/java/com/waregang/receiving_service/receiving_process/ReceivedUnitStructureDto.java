package com.waregang.receiving_service.receiving_process;

import java.util.List;

public record ReceivedUnitStructureDto(
        String lpn,
        List<ReceivedUnitStructureDto> childUnits,
        List<ReceivedContentStructureDto> contents
) {}
