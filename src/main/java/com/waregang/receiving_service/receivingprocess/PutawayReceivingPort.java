package com.waregang.receiving_service.receivingprocess;

import java.util.List;
import java.util.UUID;

public interface PutawayReceivingPort {
    List<ReceivedUnitStructureDto> findRootUnitsByWorkerSessionId(UUID workerSessionId);
}
