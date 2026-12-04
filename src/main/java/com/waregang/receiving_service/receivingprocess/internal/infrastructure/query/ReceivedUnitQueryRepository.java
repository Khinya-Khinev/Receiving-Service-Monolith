package com.waregang.receiving_service.receivingprocess.internal.infrastructure.query;

import com.waregang.receiving_service.receivingprocess.internal.domain.ReceivedUnitJpa;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.ReceivedUnitNodeProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ReceivedUnitQueryRepository extends JpaRepository<ReceivedUnitJpa, UUID> {

    @Query("""
            SELECT COUNT(u)
            FROM ReceivedUnitJpa u
            JOIN WorkerReceivingSessionJpa s ON u.workerSessionId = s.id
            WHERE s.workerId = :workerId
              AND s.completedAt BETWEEN :startOfDay AND :endOfDay
            """)
    long countUnitsScannedByWorkerId(
            @Param("workerId") UUID workerId,
            @Param("startOfDay") Instant startOfDay,
            @Param("endOfDay") Instant endOfDay
    );

    @Query("""
            SELECT new com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.ReceivedUnitNodeProjection(
                u.id,
                u.lpn,
                p.id
            )
            FROM ReceivedUnitJpa u
            LEFT JOIN u.parentUnit p
            WHERE u.workerSessionId = :workerSessionId
            """)
    List<ReceivedUnitNodeProjection> findAllUnitsByWorkerSessionId(@Param("workerSessionId") UUID workerSessionId);
}
