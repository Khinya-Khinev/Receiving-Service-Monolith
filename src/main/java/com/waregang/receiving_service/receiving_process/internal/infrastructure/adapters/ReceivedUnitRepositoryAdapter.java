package com.waregang.receiving_service.receiving_process.internal.infrastructure.adapters;

import com.waregang.receiving_service.common.internal.infrastructure.DatabaseExceptionTranslator;
import com.waregang.receiving_service.receiving_process.internal.domain.model.ReceivedUnit;
import com.waregang.receiving_service.receiving_process.internal.application.ports.ReceivedUnitRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_entities.ReceivedUnitJpa;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.jpa_repositories.ReceivedUnitRepositoryJpa;
import com.waregang.receiving_service.receiving_process.internal.infrastructure.mappers.ReceivedUnitMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class ReceivedUnitRepositoryAdapter implements ReceivedUnitRepositoryPort {

    private final ReceivedUnitRepositoryJpa jpaRepository;
    private final ReceivedUnitMapper mapper;
    private final DatabaseExceptionTranslator databaseExceptionTranslator;

    @Override
    public ReceivedUnit save(ReceivedUnit unit) {
        try {
            ReceivedUnitJpa jpaEntity = mapper.toJpa(unit);
            ReceivedUnitJpa savedEntity = jpaRepository.saveAndFlush(jpaEntity);
            return mapper.toDomain(savedEntity);
        } catch (DataIntegrityViolationException e) {
            throw databaseExceptionTranslator.translate(e);
        }
    }

    @Override
    public Optional<ReceivedUnit> findById(UUID id) {
        return jpaRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<ReceivedUnit> findAll() {
        return jpaRepository.findAll().stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<ReceivedUnit> findAllRootUnitsByWorkerSessionId(UUID workerSessionId) {
        return jpaRepository.findAllByWorkerSessionIdAndParentUnitIsNull(workerSessionId).stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public List<ReceivedUnit> findAllByReceiptId(UUID receiptId) {
        return jpaRepository.findAllByReceiptId(receiptId).stream()
                .map(mapper::toDomain)
                .collect(Collectors.toList());
    }

    @Override
    public long countUnitsScannedByWorkerId(UUID workerId, java.time.LocalDateTime startOfDay, java.time.LocalDateTime endOfDay) {
        return jpaRepository.countUnitsScannedByWorkerId(workerId, startOfDay, endOfDay);
    }
}