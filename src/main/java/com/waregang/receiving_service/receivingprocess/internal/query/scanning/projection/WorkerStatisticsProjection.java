package com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection;

public record WorkerStatisticsProjection(
        long receiptsReceived,
        long unitsScanned
) {
}
