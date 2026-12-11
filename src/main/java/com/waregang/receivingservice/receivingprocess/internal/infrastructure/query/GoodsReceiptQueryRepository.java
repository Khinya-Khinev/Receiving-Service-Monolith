package com.waregang.receivingservice.receivingprocess.internal.infrastructure.query;

import com.waregang.receivingservice.common.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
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

    // TODO: Replace JPA entity-loading findAll(...).map(...) with direct Criteria projection (CQRS).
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

    // Unit type is omitted from received unit projections until received_handling_units stores a type.
    @Query("""
            SELECT
                u.id,
                u.lpn,
                p.lpn
            FROM ReceivedUnitJpa u
            LEFT JOIN u.parentUnit p
            WHERE u.receiptId = :receiptId
            """)
    List<ReceivedUnitDetailsProjection> findUnitDetailsByReceiptId(@Param("receiptId") UUID receiptId);

    // TODO: Ensure deterministic default ORDER BY / id tie-breaker and consider countQuery without unnecessary LEFT JOIN.
    @Query("""
            SELECT
                u.id,
                u.lpn,
                p.lpn
            FROM ReceivedUnitJpa u
            LEFT JOIN u.parentUnit p
            WHERE u.receiptId = :receiptId
            """)
    Page<ReceivedUnitDetailsProjection> findUnitDetailsPageByReceiptId(
            @Param("receiptId") UUID receiptId,
            Pageable pageable
    );

    // TODO: Optimize leading-wildcard LIKE '%...%' (pg_trgm index or prefix match), escape LIKE wildcards, and add tie-breaker sort.
    @Query("""
            SELECT
                u.id,
                u.lpn,
                p.lpn
            FROM ReceivedUnitJpa u
            JOIN u.parentUnit p
            WHERE u.receiptId = :receiptId
              AND p.lpn LIKE CONCAT('%', :parentLpn, '%')
            """)
    Page<ReceivedUnitDetailsProjection> findUnitDetailsPageByReceiptIdAndParentLpn(
            @Param("receiptId") UUID receiptId,
            @Param("parentLpn") String parentLpn,
            Pageable pageable
    );

    @Query("SELECT COUNT(u) > 0 FROM ReceivedUnitJpa u WHERE u.id = :unitId AND u.receiptId = :receiptId")
    boolean existsUnitByIdAndReceiptId(@Param("unitId") UUID unitId, @Param("receiptId") UUID receiptId);

    // TODO: Combine received unit count and quantity sum (or cache/maintain totals) instead of running two separate queries per ASN summary.
    @Query("""
            SELECT COUNT(u)
            FROM ReceivedUnitJpa u
            JOIN GoodsReceiptJpa gr ON u.receiptId = gr.id
            WHERE gr.asnId = :asnId
            """)
    long countReceivedUnitsByAsnId(@Param("asnId") UUID asnId);

    @Query("""
            SELECT COALESCE(SUM(rc.quantity), 0L)
            FROM ReceivedContentJpa rc
            JOIN rc.containerUnit rhu
            JOIN GoodsReceiptJpa gr ON rhu.receiptId = gr.id
            WHERE gr.asnId = :asnId
            """)
    long sumReceivedQuantityByAsnId(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                c.sku,
                c.quantity
            FROM ReceivedContentJpa c
            WHERE c.containerUnit.id = :unitId
              AND c.containerUnit.receiptId = :receiptId
            ORDER BY c.sku
            """)
    List<SkuQuantityDto> findUnitContents(@Param("receiptId") UUID receiptId, @Param("unitId") UUID unitId);

    @Query("""
            SELECT
                u.lpn,
                c.sku,
                c.quantity
            FROM ReceivedContentJpa c
            JOIN c.containerUnit u
            WHERE u.receiptId = :receiptId
            """)
    List<ReceivedContentDetailsProjection> findContentDetailsByReceiptId(@Param("receiptId") UUID receiptId);
}
