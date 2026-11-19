package com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_repositories;

import com.waregang.receiving_service.receiving_process.internal.domain.model.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_entities.WorkerReceivingSessionJpa;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface WorkerReceivingSessionRepositoryJpa extends JpaRepository<WorkerReceivingSessionJpa, UUID> {
    boolean existsByWorkerIdAndStatus(
            UUID workerId,
            WorkerReceivingSessionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<WorkerReceivingSessionJpa> findWithLockByWorkerIdAndStatus(
            UUID workerId,
            WorkerReceivingSessionStatus status);


    Optional<WorkerReceivingSessionJpa> findByWorkerId(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<WorkerReceivingSessionJpa> findWithLockByWorkerId(UUID id);

    boolean existsByReceiptIdAndStatus(
            UUID receiptId,
            WorkerReceivingSessionStatus workerReceivingSessionStatus);

    @Query("""
            select 
                    count(distinct s.receiptId) 
            from 
                    WorkerReceivingSessionJpa s 
            where 
                    s.workerId = :workerId 
            and 
                    s.status = 'COMPLETED'
            and
                    s.completedAt between :startOfDay and :endOfDay
                                """)
    long countCompletedReceiptsByWorkerId(@Param("workerId") UUID workerId,
                                          @Param("startOfDay") java.time.LocalDateTime startOfDay,
                                          @Param("endOfDay") java.time.LocalDateTime endOfDay);

}
