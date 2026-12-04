package com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories;

import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.UUID;

public interface GoodsReceiptRepositoryJpa extends JpaRepository<GoodsReceiptJpa, UUID>, JpaSpecificationExecutor<GoodsReceiptJpa> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GoodsReceiptJpa> findWithLockById(UUID receiptId);
}