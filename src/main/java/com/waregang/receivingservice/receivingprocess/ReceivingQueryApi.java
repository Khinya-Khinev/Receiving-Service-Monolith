package com.waregang.receivingservice.receivingprocess;

import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedUnitStructureDto;

import java.util.List;
import java.util.UUID;

/**
 * Public read API for asynchronous event consumers to fetch full payloads on callback
 * (analogous to a REST/gRPC query endpoint called after receiving a thin Kafka event).
 */
public interface ReceivingQueryApi {
    List<ReceivedUnitStructureDto> findRootUnitsByWorkerSessionId(UUID workerSessionId);
    List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId);
}
