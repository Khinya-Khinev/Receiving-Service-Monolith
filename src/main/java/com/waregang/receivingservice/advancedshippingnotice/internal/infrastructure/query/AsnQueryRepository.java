package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnExpectedSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.common.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AsnQueryRepository extends Repository<AdvancedShippingNoticeJpa, UUID> {

    boolean existsById(UUID asnId);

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

    // TODO: Optimize correlated scalar subqueries (evaluate single aggregate query or materialized summary totals).
    @Query("""
            SELECT
                a.id,
                a.asnNumber,
                a.vendorName,
                a.status,
                a.arrivalTimeline.expected,
                a.arrivalTimeline.actual,
                (SELECT COUNT(hu) FROM HandlingUnitJpa hu WHERE hu.asn.id = a.id),
                (SELECT COALESCE(SUM(c.quantity), 0L) FROM ContentJpa c WHERE c.containerUnit.asn.id = a.id)
            FROM AdvancedShippingNoticeJpa a
            WHERE a.id = :asnId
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
            ORDER BY c.sku
            """)
    List<SkuQuantityDto> findUnitContents(@Param("asnId") UUID asnId, @Param("unitId") UUID unitId);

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
