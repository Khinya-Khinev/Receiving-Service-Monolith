package com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection;

public record WorkerStatisticsProjection(
        long receiptsReceived,
        long unitsScanned
) {
}
