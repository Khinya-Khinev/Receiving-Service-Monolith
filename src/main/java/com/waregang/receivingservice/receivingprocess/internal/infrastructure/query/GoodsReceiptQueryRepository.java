package com.waregang.receivingservice.receivingprocess.internal.infrastructure.query;

import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedTotalsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GoodsReceiptQueryRepository extends Repository<GoodsReceiptJpa, UUID> {

    boolean existsById(UUID receiptId);

    @Query("SELECT g.warehouseId FROM GoodsReceiptJpa g WHERE g.id = :receiptId")
    Optional<String> findWarehouseIdById(@Param("receiptId") UUID receiptId);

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

    @Query(
            value = """
                    SELECT
                        u.id,
                        u.lpn,
                        p.lpn
                    FROM ReceivedUnitJpa u
                    LEFT JOIN u.parentUnit p
                    WHERE u.receiptId = :receiptId
                    """,
            countQuery = """
                    SELECT COUNT(u)
                    FROM ReceivedUnitJpa u
                    WHERE u.receiptId = :receiptId
                    """
    )
    Page<ReceivedUnitDetailsProjection> findUnitDetailsPageByReceiptId(
            @Param("receiptId") UUID receiptId,
            Pageable pageable
    );

    @Query(
            value = """
                    SELECT
                        u.id,
                        u.lpn,
                        p.lpn
                    FROM ReceivedUnitJpa u
                    JOIN u.parentUnit p
                    WHERE u.receiptId = :receiptId
                      AND LOWER(p.lpn) LIKE :parentLpnPrefix ESCAPE '\\'
                    """,
            countQuery = """
                    SELECT COUNT(u)
                    FROM ReceivedUnitJpa u
                    JOIN u.parentUnit p
                    WHERE u.receiptId = :receiptId
                      AND LOWER(p.lpn) LIKE :parentLpnPrefix ESCAPE '\\'
                    """
    )
    Page<ReceivedUnitDetailsProjection> findUnitDetailsPageByReceiptIdAndParentLpn(
            @Param("receiptId") UUID receiptId,
            @Param("parentLpnPrefix") String parentLpnPrefix,
            Pageable pageable
    );

    @Query("SELECT COUNT(u) > 0 FROM ReceivedUnitJpa u WHERE u.id = :unitId AND u.receiptId = :receiptId")
    boolean existsUnitByIdAndReceiptId(@Param("unitId") UUID unitId, @Param("receiptId") UUID receiptId);

    @Query("""
            SELECT
                COUNT(DISTINCT rhu.id),
                COALESCE(SUM(rc.quantity), 0L)
            FROM GoodsReceiptJpa gr
            LEFT JOIN ReceivedUnitJpa rhu ON rhu.receiptId = gr.id
            LEFT JOIN ReceivedContentJpa rc ON rc.containerUnit = rhu
            WHERE gr.asnId = :asnId
            """)
    ReceivedTotalsProjection findReceivedTotalsByAsnId(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                c.sku,
                c.quantity
            FROM ReceivedContentJpa c
            JOIN GoodsReceiptJpa gr ON c.containerUnit.receiptId = gr.id
            WHERE c.containerUnit.id = :unitId
              AND c.containerUnit.receiptId = :receiptId
              AND gr.warehouseId = :warehouseId
            ORDER BY c.sku
            """)
    List<SkuQuantityDto> findUnitContents(
            @Param("receiptId") UUID receiptId,
            @Param("unitId") UUID unitId,
            @Param("warehouseId") String warehouseId
    );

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
