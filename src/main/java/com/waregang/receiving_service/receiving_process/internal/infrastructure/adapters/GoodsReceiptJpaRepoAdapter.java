package com.waregang.receiving_service.receiving_process.internal.infrastructure.adapters;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.common.internal.infrastructure.DatabaseExceptionTranslator;
import com.waregang.receiving_service.receiving_process.internal.domain.model.GoodsReceipt;
import com.waregang.receiving_service.receiving_process.internal.application.ports.GoodsReceiptRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_entities.GoodsReceiptJpa;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.mappers.GoodsReceiptMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@RequiredArgsConstructor

@Repository
public class GoodsReceiptJpaRepoAdapter implements GoodsReceiptRepositoryPort {
    private final GoodsReceiptRepositoryJpa repositoryJpa;

    private final GoodsReceiptMapper mapper;
    private final DatabaseExceptionTranslator databaseExceptionTranslator;

    @Override
    public GoodsReceipt save(GoodsReceipt receipt) {
        try {
            GoodsReceiptJpa saved = repositoryJpa.save(mapper.toJpa(receipt));

            return mapper.toDomain(saved);
        } catch (DataIntegrityViolationException e) {
            throw databaseExceptionTranslator.translate(e);
        }
    }

    @Override
    public GoodsReceipt update(GoodsReceipt receipt) {
        try {
            GoodsReceiptJpa receiptJpa = repositoryJpa.findById(receipt.getId())
                    .orElseThrow(() -> AppException.of(ReceivingErrorCode.RECEIPT_NOT_FOUND)
                            .with("receipt_id", receipt.getId()));

            mapper.updateJpaFromDomain(receiptJpa, receipt);

            return mapper.toDomain(receiptJpa);
        } catch (DataIntegrityViolationException e) {
            throw databaseExceptionTranslator.translate(e);
        }
    }

    @Override
    public Optional<GoodsReceipt> findWithLockById(UUID receiptId) {
        return repositoryJpa.findWithLockById(receiptId).map(mapper::toDomain);
    }

    @Override
    public Page<GoodsReceiptJpa> findAll(Specification<GoodsReceiptJpa> spec, Pageable pageable) {
        return repositoryJpa.findAll(spec, pageable);
    }

    @Override
    public Optional<GoodsReceipt> findById(UUID receiptId) {
        return repositoryJpa.findById(receiptId).map(mapper::toDomain);
    }
}