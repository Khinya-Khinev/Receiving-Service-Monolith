package com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.persistance;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface HandlingUnitRepositoryJpa extends JpaRepository<HandlingUnitJpa, UUID> {
    boolean existsByLpnAndAsn_Id(String lpn, UUID asnId);
}