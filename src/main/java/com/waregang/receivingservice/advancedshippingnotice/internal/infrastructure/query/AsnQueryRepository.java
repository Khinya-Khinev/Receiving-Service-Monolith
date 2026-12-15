package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnExpectedSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AsnQueryRepository extends Repository<AdvancedShippingNoticeJpa, UUID> {

    boolean existsById(UUID asnId);

    @Query("SELECT a.warehouseId FROM AdvancedShippingNoticeJpa a WHERE a.id = :asnId")
    Optional<String> findWarehouseIdById(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                a.id,
                a.asnNumber,
                a.vendorName,
                a.status,
                a.arrivalTimeline.expected,
                a.arrivalTimeline.actual
            FROM AdvancedShippingNoticeJpa a
            WHERE a.id = :asnId
            """)
    Optional<AsnSummaryProjection> findSummaryById(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                a.id,
                a.asnNumber,
                a.vendorName,
                a.status,
                a.arrivalTimeline.expected,
                a.arrivalTimeline.actual,
                COUNT(DISTINCT hu.id),
                COALESCE(SUM(c.quantity), 0L)
            FROM AdvancedShippingNoticeJpa a
            LEFT JOIN HandlingUnitJpa hu ON hu.asn = a
            LEFT JOIN ContentJpa c ON c.containerUnit = hu
            WHERE a.id = :asnId
            GROUP BY
                a.id,
                a.asnNumber,
                a.vendorName,
                a.status,
                a.arrivalTimeline.expected,
                a.arrivalTimeline.actual
            """)
    Optional<AsnExpectedSummaryProjection> findExpectedSummaryById(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                a.id,
                a.warehouseId,
                a.receivingMode,
                a.asnNumber
            FROM AdvancedShippingNoticeJpa a
            WHERE a.id = :asnId
            """)
    Optional<AsnInfo> findAsnInfoById(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                hu.id,
                hu.type,
                hu.lpn,
                p.lpn
            FROM HandlingUnitJpa hu
            LEFT JOIN
                hu.parentUnit p
            WHERE hu.asn.id = :asnId
            """)
    List<AsnUnitProjection> findUnitProjectionsByAsnId(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                c.sku,
                c.quantity
            FROM ContentJpa c
            WHERE c.containerUnit.id = :unitId
              AND c.containerUnit.asn.id = :asnId
              AND c.containerUnit.asn.warehouseId = :warehouseId
            ORDER BY c.sku
            """)
    List<SkuQuantityDto> findUnitContents(@Param("asnId") UUID asnId, @Param("unitId") UUID unitId, @Param("warehouseId") String warehouseId);

    @Query("""
            SELECT
                hu.lpn,
                c.sku,
                c.quantity
            FROM ContentJpa c
            JOIN c.containerUnit hu
            WHERE hu.asn.id = :asnId
            """)
    List<AsnContentProjection> findContentProjectionsByAsnId(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                c.sku,
                SUM(c.quantity)
            FROM
                ContentJpa c
            WHERE
                c.containerUnit.asn.id = :asnId
            GROUP BY
                c.sku
            """)
    List<SkuQuantityDto> findExpectedSkuQuantities(@Param("asnId") UUID asnId);
}
