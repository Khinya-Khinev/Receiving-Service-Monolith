package com.waregang.receiving_service.receiving_process.internal.application.ports;

import com.waregang.receiving_service.receiving_process.internal.domain.model.ReceivedUnit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReceivedUnitRepositoryPort {
    ReceivedUnit save(ReceivedUnit unit);
    Optional<ReceivedUnit> findById(UUID id);
    List<ReceivedUnit> findAll();
    List<ReceivedUnit> findAllRootUnitsByWorkerSessionId(UUID workerSessionId);
    List<ReceivedUnit> findAllByReceiptId(UUID receiptId);

    long countUnitsScannedByWorkerId(UUID workerId, java.time.LocalDateTime startOfDay, java.time.LocalDateTime endOfDay);

}