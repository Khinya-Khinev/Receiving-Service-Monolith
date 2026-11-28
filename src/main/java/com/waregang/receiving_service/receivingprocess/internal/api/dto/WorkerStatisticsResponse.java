package com.waregang.receiving_service.receivingprocess.internal.api.dto;

public record WorkerStatisticsResponse(
        long receiptsReceived,
        long unitsScanned
) {}
