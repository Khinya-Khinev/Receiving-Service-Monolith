package com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.persistance;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AdvancedShippingNoticeRepositoryJpa extends JpaRepository<AdvancedShippingNoticeJpa, UUID> {

    Optional<AdvancedShippingNoticeJpa> findByAsnNumber(String asn);

    @EntityGraph(attributePaths = {
            "handlingUnits",
            "handlingUnits.contents"
    })
    @Query("""
            SELECT d
            FROM AdvancedShippingNoticeJpa d
            WHERE d.id = :deliveryId
            """)
    Optional<AdvancedShippingNoticeJpa> findByIdWithHandlingUnits(@Param("deliveryId") UUID deliveryId);
}
