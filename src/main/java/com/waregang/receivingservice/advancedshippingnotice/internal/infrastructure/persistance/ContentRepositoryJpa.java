package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.ContentJpa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ContentRepositoryJpa extends JpaRepository<ContentJpa, UUID> {

    @Query("""
            SELECT EXISTS (
                SELECT 1
                FROM ContentJpa c
                JOIN c.containerUnit hu
                WHERE c.sku = :sku AND hu.asn.id = :asnId
            )
            """)
    boolean existsBySkuAndAsn_Id(@Param("sku") String sku,
                                 @Param("asnId") UUID asnId);
}