package com.waregang.receiving_service.receivingprocess.internal.query.scanning;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.receivingprocess.AsnPort;
import com.waregang.receiving_service.receivingprocess.ReceivedContentStructureDto;
import com.waregang.receiving_service.receivingprocess.ReceivedUnitStructureDto;
import com.waregang.receiving_service.receivingprocess.ReceivingProcessQueryApi;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.query.ReceivedContentQueryRepository;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.query.ReceivedUnitQueryRepository;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.query.WorkerSessionQueryRepository;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.ReceivedContentNodeProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.ReceivedUnitNodeProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerSessionValidationProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerStatisticsProjection;
import com.waregang.receiving_service.security.UserPrincipal;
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
@Transactional(readOnly = true)
public class ReceivingProcessQueryService implements ReceivingProcessQueryApi {

    private static final String WORKER_ID = "worker_id";

    private final AsnPort asnInfoPort;
    private final WorkerSessionQueryRepository workerSessionQueryRepository;
    private final ReceivedUnitQueryRepository receivedUnitQueryRepository;
    private final ReceivedContentQueryRepository receivedContentQueryRepository;

    public boolean checkIfLpnInAsn(UserPrincipal worker, String lpn) {
        WorkerSessionValidationProjection session = findActiveValidationSession(worker.id());
        try {
            asnInfoPort.validateScannedHuAgainstAsn(lpn, session.asnId());
            return true;
        } catch (AppException e) {
            if (e.getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN) {
                return false;
            }
            throw e;
        }
    }

    public boolean checkIfSkuInAsn(UserPrincipal worker, String sku) {
        WorkerSessionValidationProjection session = findActiveValidationSession(worker.id());
        try {
            asnInfoPort.validateScannedContentAgainstAsn(sku, session.asnId());
            return true;
        } catch (AppException e) {
            if (e.getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN) {
                return false;
            }
            throw e;
        }
    }

    public WorkerSessionProjection getCurrentSession(UUID workerId) {
        WorkerSessionProjection session = workerSessionQueryRepository.findSessionByWorkerId(workerId)
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.WORKER_SESSION_NOT_FOUND)
                        .with(WORKER_ID, workerId));
        validateSessionInProcess(workerId, session.status());
        return session;
    }

    public WorkerStatisticsProjection getWorkerStatistics(UUID workerId, LocalDate date) {
        Instant startOfDay = date.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant endOfDay = date.atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC);

        long receiptsCount = workerSessionQueryRepository.countCompletedReceiptsByWorkerId(workerId, startOfDay, endOfDay);
        long unitsScannedCount = receivedUnitQueryRepository.countUnitsScannedByWorkerId(workerId, startOfDay, endOfDay);

        return new WorkerStatisticsProjection(receiptsCount, unitsScannedCount);
    }

    @Override
    public List<ReceivedUnitStructureDto> findRootUnitsByWorkerSessionId(UUID workerSessionId) {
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

        return units.stream()
                .filter(unit -> unit.parentUnitId() == null)
                .map(root -> toStructureDto(root, childrenByParentId, contentsByUnitId))
                .toList();
    }

    @Override
    public List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId) {
        return receivedContentQueryRepository.findActualSkuQuantitiesByReceiptId(receiptId);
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
