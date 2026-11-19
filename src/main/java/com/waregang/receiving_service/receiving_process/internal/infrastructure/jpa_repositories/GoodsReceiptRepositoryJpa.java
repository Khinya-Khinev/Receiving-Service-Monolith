package com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_repositories;

import com.waregang.receiving_service.receiving_process.internal.domain.GoodsReceiptDto;
import com.waregang.receiving_service.receiving_process.internal.domain.model.GoodsReceiptStatus;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_entities.GoodsReceiptJpa;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GoodsReceiptRepositoryJpa extends JpaRepository<GoodsReceiptJpa, UUID>, JpaSpecificationExecutor<GoodsReceiptJpa> {

    @Query("""
            SELECT new com.waregang.receiving_service.receiving_process.internal.domain.GoodsReceiptDto(
                gr.id,
                gr.status,
                gr.warehouseId,
                gr.gateNumber,
                gr.managerId,
                asn.receivingMode,
                gr.asnId
            )
            FROM 
                GoodsReceiptJpa gr
            JOIN 
                AdvancedShippingNoticeJpa asn 
            ON 
                gr.asnId = asn.id
            WHERE 
                gr.status = :status AND gr.warehouseId = :warehouseId
            """)
    List<GoodsReceiptDto> findAllDtosByStatusAndWarehouseId(
            @Param("status") GoodsReceiptStatus status,
            @Param("warehouseId") String warehouseId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GoodsReceiptJpa> findWithLockById(UUID receiptId);
}