package com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.receivingprocess.dto.AsnInfo;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AsnQueryRepository extends Repository<AdvancedShippingNoticeJpa, UUID> {

    boolean existsById(UUID asnId);

    @Query("""
            SELECT new com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnSummaryProjection(
                a.id,
                a.asnNumber,
                a.vendorName,
                a.status,
                a.arrivalTimeline.expected,
                a.arrivalTimeline.actual
            )
            FROM AdvancedShippingNoticeJpa a
            WHERE a.id = :asnId
            """)
    Optional<AsnSummaryProjection> findSummaryById(@Param("asnId") UUID asnId);

    @Query("""
            SELECT new com.waregang.receiving_service.receivingprocess.dto.AsnInfo(
                a.id,
                a.warehouseId,
                a.receivingMode,
                a.asnNumber
            )
            FROM AdvancedShippingNoticeJpa a
            WHERE a.id = :asnId
            """)
    Optional<AsnInfo> findAsnInfoById(@Param("asnId") UUID asnId);

    @Query("""
            SELECT new com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnUnitProjection(
                hu.type,
                hu.lpn,
                p.lpn
            )
            FROM HandlingUnitJpa hu
            LEFT JOIN hu.parentUnit p
            WHERE hu.asn.id = :asnId
            """)
    List<AsnUnitProjection> findUnitProjectionsByAsnId(@Param("asnId") UUID asnId);

    @Query("""
            SELECT new com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnContentProjection(
                hu.lpn,
                c.sku,
                c.quantity
            )
            FROM ContentJpa c
            JOIN c.containerUnit hu
            WHERE hu.asn.id = :asnId
            """)
    List<AsnContentProjection> findContentProjectionsByAsnId(@Param("asnId") UUID asnId);

    @Query("""
            SELECT
                new com.waregang.receiving_service.common.SkuQuantityDto(c.sku, SUM(c.quantity))
            FROM
                ContentJpa c
            WHERE
                c.containerUnit.asn.id = :asnId
            GROUP BY
                c.sku
            """)
    List<SkuQuantityDto> findExpectedSkuQuantities(@Param("asnId") UUID asnId);
}
