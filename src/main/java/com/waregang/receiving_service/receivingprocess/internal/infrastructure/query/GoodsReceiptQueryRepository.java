package com.waregang.receiving_service.receivingprocess.internal.infrastructure.query;

import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface GoodsReceiptQueryRepository
        extends JpaRepository<GoodsReceiptJpa, UUID>, JpaSpecificationExecutor<GoodsReceiptJpa> {

    default Page<GoodsReceiptSummaryProjection> findProjectedAll(
            GoodsReceiptSearchCriteria criteria,
            Pageable pageable
    ) {
        Specification<GoodsReceiptJpa> spec = Specification
                .where(GoodsReceiptSpecification.hasStatus(criteria.status()))
                .and(GoodsReceiptSpecification.hasWarehouseId(criteria.warehouseId()));

        return findAll(spec, pageable).map(jpa -> new GoodsReceiptSummaryProjection(
                jpa.getId(),
                jpa.getStatus(),
                jpa.getWarehouseId(),
                jpa.getGateNumber(),
                jpa.getManagerId(),
                jpa.getReceivingMode(),
                jpa.getAsnId()
        ));
    }

    @Query("""
            SELECT new com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection(
                'DEFAULT',
                u.lpn,
                p.lpn
            )
            FROM ReceivedUnitJpa u
            LEFT JOIN u.parentUnit p
            WHERE u.receiptId = :receiptId
            """)
    List<ReceivedUnitDetailsProjection> findUnitDetailsByReceiptId(@Param("receiptId") UUID receiptId);

    @Query("""
            SELECT new com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection(
                u.lpn,
                c.sku,
                c.quantity
            )
            FROM ReceivedContentJpa c
            JOIN c.containerUnit u
            WHERE u.receiptId = :receiptId
            """)
    List<ReceivedContentDetailsProjection> findContentDetailsByReceiptId(@Param("receiptId") UUID receiptId);
}
