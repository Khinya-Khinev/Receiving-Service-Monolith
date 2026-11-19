package com.waregang.receiving_service.receiving_process.internal.application.ports;

import com.waregang.receiving_service.receiving_process.internal.domain.model.WorkerReceivingSession;
import com.waregang.receiving_service.receiving_process.internal.domain.model.WorkerReceivingSessionStatus;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface WorkerReceivingSessionRepositoryPort {
    boolean existsByReceiptIdAndStatus(UUID receiptId, WorkerReceivingSessionStatus workerReceivingSessionStatus);

    boolean existsByWorkerIdAndStatus(UUID id, WorkerReceivingSessionStatus workerReceivingSessionStatus);

    long countCompletedReceiptsByWorkerId(UUID workerId, java.time.LocalDateTime startOfDay, java.time.LocalDateTime endOfDay);

    WorkerReceivingSession save(WorkerReceivingSession session);

    WorkerReceivingSession update(WorkerReceivingSession session);

    Optional<WorkerReceivingSession> findByWorkerIdAndStatus(UUID id, WorkerReceivingSessionStatus workerReceivingSessionStatus);

    Set<WorkerReceivingSession> findAll();

    Optional<WorkerReceivingSession> findByWorkerId(UUID id);

    Optional<WorkerReceivingSession> findByWorkerIdWithLock(UUID id);
}
