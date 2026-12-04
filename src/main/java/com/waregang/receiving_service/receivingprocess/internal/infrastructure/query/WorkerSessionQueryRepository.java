package com.waregang.receiving_service.receivingprocess.internal.infrastructure.query;

import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionJpa;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerSessionValidationProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WorkerSessionQueryRepository extends JpaRepository<WorkerReceivingSessionJpa, UUID> {

    @Query("""
            SELECT new com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection(
                s.id,
                s.workerId,
                s.receiptId,
                s.asnId,
                s.status,
                s.receivingMode,
                s.currentUnitLpnPath,
                s.currentUnitId
            )
            FROM WorkerReceivingSessionJpa s
            WHERE s.workerId = :workerId
            """)
    Optional<WorkerSessionProjection> findSessionByWorkerId(@Param("workerId") UUID workerId);

    @Query("""
            SELECT new com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerSessionValidationProjection(
                s.asnId,
                s.status
            )
            FROM WorkerReceivingSessionJpa s
            WHERE s.workerId = :workerId
            """)
    Optional<WorkerSessionValidationProjection> findValidationByWorkerId(@Param("workerId") UUID workerId);

    @Query("""
            SELECT COUNT(DISTINCT s.receiptId)
            FROM WorkerReceivingSessionJpa s
            WHERE s.workerId = :workerId
              AND s.status = 'COMPLETED'
              AND s.completedAt BETWEEN :startOfDay AND :endOfDay
            """)
    long countCompletedReceiptsByWorkerId(
            @Param("workerId") UUID workerId,
            @Param("startOfDay") Instant startOfDay,
            @Param("endOfDay") Instant endOfDay
    );
}
