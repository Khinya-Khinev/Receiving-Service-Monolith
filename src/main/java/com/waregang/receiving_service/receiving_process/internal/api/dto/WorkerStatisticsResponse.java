package com.waregang.receiving_service.receiving_process.internal.api.dto;

public record WorkerStatisticsResponse(
        long receiptsReceived,
        long unitsScanned
) {}
