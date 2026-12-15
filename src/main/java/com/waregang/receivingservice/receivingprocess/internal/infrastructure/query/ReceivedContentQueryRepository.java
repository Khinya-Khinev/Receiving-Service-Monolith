package com.waregang.receivingservice.receivingprocess.internal.infrastructure.query;

import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivedContentJpa;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.ReceivedContentNodeProjection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ReceivedContentQueryRepository extends JpaRepository<ReceivedContentJpa, UUID> {

    @Query("""
            SELECT
                cu.id,
                cu.lpn,
                rc.sku,
                rc.quantity
            FROM ReceivedContentJpa rc
            JOIN rc.containerUnit cu
            WHERE cu.workerSessionId = :workerSessionId
            """)
    List<ReceivedContentNodeProjection> findAllContentsByWorkerSessionId(@Param("workerSessionId") UUID workerSessionId);

    @Query("""
            SELECT
                rc.sku,
                SUM(rc.quantity)
            FROM ReceivedContentJpa rc
            JOIN rc.containerUnit rhu
            WHERE rhu.receiptId = :receiptId
            GROUP BY rc.sku
            """)
    List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(@Param("receiptId") UUID receiptId);
}
