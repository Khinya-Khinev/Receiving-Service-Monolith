package com.waregang.receiving_service.receivingprocess.internal.infrastructure.adapters;

import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.common.internal.infrastructure.DatabaseExceptionTranslator;
import com.waregang.receiving_service.receivingprocess.ReceiptDiscrepancyPort;
import com.waregang.receiving_service.receivingprocess.internal.application.ports.ReceivedContentRepositoryPort;
import com.waregang.receiving_service.receivingprocess.internal.domain.model.ReceivedContent;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_entities.ReceivedContentJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.ReceivedContentRepositoryJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.mappers.ReceivedContentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ReceivedContentRepositoryAdapter implements ReceivedContentRepositoryPort, ReceiptDiscrepancyPort {

    private final ReceivedContentRepositoryJpa jpaRepository;
    private final ReceivedContentMapper mapper;
    private final DatabaseExceptionTranslator databaseExceptionTranslator;

    @Override
    public ReceivedContent save(ReceivedContent content) {
        try {
            ReceivedContentJpa jpaEntity = mapper.toJpa(content);
            ReceivedContentJpa savedEntity = jpaRepository.saveAndFlush(jpaEntity);
            return mapper.toDomain(savedEntity);
        } catch (DataIntegrityViolationException e) {
            throw databaseExceptionTranslator.translate(e);
        }
    }

    @Override
    public List<ReceivedContent> findAll() {
        return jpaRepository.findAll().stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId) {
        return jpaRepository.findActualSkuQuantitiesByReceiptId(receiptId);
    }
}