package com.waregang.receivingservice.receivingprocess.internal.query.scanning;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.*;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedContentStructureDto;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedUnitStructureDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.ReceivedContentQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.ReceivedUnitQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.WorkerSessionQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.ReceivedContentNodeProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.ReceivedUnitNodeProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerSessionValidationProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerStatisticsProjection;
import com.waregang.receivingservice.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class ReceivingQueryService implements ReceivingQueryApi {

    private static final String WORKER_ID = "worker_id";

    private final AsnReceivingPort asnPort;
    private final WorkerSessionQueryRepository workerSessionQueryRepository;
    private final GoodsReceiptQueryRepository goodsReceiptQueryRepository;
    private final ReceivedUnitQueryRepository receivedUnitQueryRepository;
    private final ReceivedContentQueryRepository receivedContentQueryRepository;

    @Transactional(readOnly = true)
    public void checkIfLpnInAsn(UserPrincipal worker, String lpn) {
        WorkerSessionValidationProjection session = findActiveValidationSession(worker.id());

        asnPort.validateLpnAgainstAsn(lpn, session.asnId());
    }

    @Transactional(readOnly = true)
    public void checkIfSkuInAsn(UserPrincipal worker, String sku) {
        WorkerSessionValidationProjection session = findActiveValidationSession(worker.id());

        asnPort.validateSkuAgainstAsn(sku, session.asnId());
    }

    @Transactional(readOnly = true)
    public WorkerSessionProjection getCurrentSession(UUID workerId) {
        WorkerSessionProjection session = workerSessionQueryRepository.findSessionByWorkerId(workerId)
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.WORKER_SESSION_NOT_FOUND)
                        .with(WORKER_ID, workerId));

        validateSessionInProcess(workerId, session.status());

        return session;
    }

    @Transactional(readOnly = true)
    public WorkerStatisticsProjection getWorkerStatistics(UUID workerId, LocalDate date) {
        Instant startOfDay = date.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant endOfDay = date.atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC);

        long receiptsCount = workerSessionQueryRepository.countCompletedReceiptsByWorkerId(workerId, startOfDay, endOfDay);
        long unitsScannedCount = receivedUnitQueryRepository.countUnitsScannedByWorkerId(workerId, startOfDay, endOfDay);

        return new WorkerStatisticsProjection(receiptsCount, unitsScannedCount);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReceivedUnitStructureDto> findRootUnitsByWorkerSessionId(UUID workerSessionId) {
        WorkerReceivingSessionStatus status = workerSessionQueryRepository.findStatusById(workerSessionId)
                .orElseThrow(() -> new IllegalStateException("Worker receiving session not found: " + workerSessionId));
        if (status != WorkerReceivingSessionStatus.COMPLETED) {
            throw new IllegalStateException(
                    "Worker receiving session " + workerSessionId + " is not COMPLETED (status=" + status + ")");
        }

        List<ReceivedUnitNodeProjection> units = receivedUnitQueryRepository.findAllUnitsByWorkerSessionId(workerSessionId);
        List<ReceivedContentNodeProjection> contents = receivedContentQueryRepository.findAllContentsByWorkerSessionId(workerSessionId);

        Map<UUID, List<ReceivedUnitNodeProjection>> childrenByParentId = units.stream()
                .filter(unit -> unit.parentUnitId() != null)
                .collect(Collectors.groupingBy(ReceivedUnitNodeProjection::parentUnitId));

        Map<UUID, List<ReceivedContentStructureDto>> contentsByUnitId = contents.stream()
                .collect(Collectors.groupingBy(
                        ReceivedContentNodeProjection::containerUnitId,
                        Collectors.mapping(
                                c -> new ReceivedContentStructureDto(c.containerLpn(), c.sku(), c.quantity()),
                                Collectors.toList()
                        )
                ));

        List<ReceivedUnitStructureDto> roots = units.stream()
                .filter(unit -> unit.parentUnitId() == null)
                .map(root -> toStructureDto(root, childrenByParentId, contentsByUnitId))
                .toList();

        int visitedCount = countNodes(roots);
        if (visitedCount != units.size()) {
            throw new IllegalStateException(
                    "Orphan or cyclic handling units detected in worker session " + workerSessionId
                            + " (visited=" + visitedCount + ", total=" + units.size() + ")");
        }
        return roots;
    }

    private static int countNodes(List<ReceivedUnitStructureDto> nodes) {
        int total = 0;
        for (ReceivedUnitStructureDto node : nodes) {
            total += 1 + countNodes(node.childUnits());
        }
        return total;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId) {
        GoodsReceiptStatus status = goodsReceiptQueryRepository.findStatusById(receiptId)
                .orElseThrow(() -> new IllegalStateException("Goods receipt not found: " + receiptId));
        if (status != GoodsReceiptStatus.CLOSED) {
            throw new IllegalStateException(
                    "Goods receipt " + receiptId + " is not CLOSED (status=" + status + ")");
        }
        return receivedContentQueryRepository
                .findActualSkuQuantitiesByReceiptId(receiptId);
    }

    private ReceivedUnitStructureDto toStructureDto(
            ReceivedUnitNodeProjection unit,
            Map<UUID, List<ReceivedUnitNodeProjection>> childrenByParentId,
            Map<UUID, List<ReceivedContentStructureDto>> contentsByUnitId
    ) {
        List<ReceivedUnitStructureDto> childDtos = childrenByParentId.getOrDefault(unit.id(), List.of()).stream()
                .map(child -> toStructureDto(child, childrenByParentId, contentsByUnitId))
                .toList();

        List<ReceivedContentStructureDto> contentDtos = contentsByUnitId.getOrDefault(unit.id(), List.of());

        return new ReceivedUnitStructureDto(unit.lpn(), childDtos, contentDtos);
    }

    private WorkerSessionValidationProjection findActiveValidationSession(UUID workerId) {
        WorkerSessionValidationProjection session = workerSessionQueryRepository.findValidationByWorkerId(workerId)
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.WORKER_SESSION_NOT_FOUND)
                        .with(WORKER_ID, workerId));
        validateSessionInProcess(workerId, session.status());
        return session;
    }

    private void validateSessionInProcess(UUID workerId, WorkerReceivingSessionStatus status) {
        if (status != WorkerReceivingSessionStatus.IN_PROCESS) {
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with(WORKER_ID, workerId)
                    .with("actual_status", status)
                    .with("expected_status", WorkerReceivingSessionStatus.IN_PROCESS);
        }
    }
}
