package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.ContentJpa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ContentRepositoryJpa extends JpaRepository<ContentJpa, UUID> {
    // TODO: Add index covering sku (or (container_unit_id, sku)) if SKU validation grows under high content volume.
    @Query("""
            SELECT
                CASE WHEN COUNT(c) > 0 THEN true
                ELSE false END
            FROM ContentJpa c
            JOIN c.containerUnit hu
            WHERE c.sku = :sku AND hu.asn.id = :asnId
            """)
    boolean existsBySkuAndAsn_Id(@Param("sku") String sku,
                                 @Param("asnId") UUID asnId);
}