package com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto;

public record WorkerStatisticsResponse(
        long receiptsReceived,
        long unitsScanned
) {}
