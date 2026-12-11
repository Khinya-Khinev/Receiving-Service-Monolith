package com.waregang.receivingservice.putaway;

import java.util.List;

public record ReceivedUnitDto(
        String lpn,
        List<ReceivedUnitDto> childUnits,
        List<ReceivedContentDto> contents
) {}
