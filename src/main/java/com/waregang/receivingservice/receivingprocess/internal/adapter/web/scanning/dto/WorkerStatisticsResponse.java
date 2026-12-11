package com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto;

public record WorkerStatisticsResponse(
        long receiptsReceived,
        long unitsScanned
) {}
