package com.waregang.receiving_service.putaway.internal;

import com.waregang.receiving_service.receivingprocess.ReceivedUnitStructureDto;

import java.util.List;
import java.util.UUID;

public interface PutawayReceiptDetailsPort {
    List<ReceivedUnitStructureDto> findRootUnitsByWorkerSessionId(UUID workerSessionId);
}
