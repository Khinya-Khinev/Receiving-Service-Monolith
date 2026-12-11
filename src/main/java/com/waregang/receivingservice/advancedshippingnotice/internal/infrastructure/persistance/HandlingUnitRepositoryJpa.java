package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface HandlingUnitRepositoryJpa extends JpaRepository<HandlingUnitJpa, UUID> {
    boolean existsByLpnAndAsn_Id(String lpn, UUID asnId);
    boolean existsByIdAndAsn_Id(UUID unitId, UUID asnId);
}