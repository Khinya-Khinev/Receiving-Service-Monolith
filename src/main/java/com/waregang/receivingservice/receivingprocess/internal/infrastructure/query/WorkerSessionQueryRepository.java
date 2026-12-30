package com.waregang.receivingservice.receivingprocess.internal.infrastructure.query;

import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerSessionValidationProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface WorkerSessionQueryRepository extends JpaRepository<WorkerReceivingSessionJpa, UUID> {

    @Query("""
            SELECT
                s.id,
                s.workerId,
                s.receiptId,
                s.asnId,
                s.status,
                s.receivingMode,
                s.currentUnitLpnPath,
                s.currentUnitId
            FROM WorkerReceivingSessionJpa s
            WHERE s.workerId = :workerId
              AND s.status = 'IN_PROCESS'
            """)
    Optional<WorkerSessionProjection> findSessionByWorkerId(@Param("workerId") UUID workerId);

    @Query("""
            SELECT
                s.asnId,
                s.status
            FROM WorkerReceivingSessionJpa s
            WHERE s.workerId = :workerId
              AND s.status = 'IN_PROCESS'
            """)
    Optional<WorkerSessionValidationProjection> findValidationByWorkerId(@Param("workerId") UUID workerId);

    @Query("SELECT s.status FROM WorkerReceivingSessionJpa s WHERE s.id = :sessionId")
    Optional<WorkerReceivingSessionStatus> findStatusById(@Param("sessionId") UUID sessionId);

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
