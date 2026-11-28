package com.waregang.receiving_service.receiving_process.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.receiving_process.internal.api.dto.*;
import com.waregang.receiving_service.receiving_process.internal.domain.model.*;
import com.waregang.receiving_service.receiving_process.AsnInfo;
import com.waregang.receiving_service.receiving_process.AsnPort;
import com.waregang.receiving_service.receiving_process.internal.application.ports.ReceivedContentRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.application.ports.ReceivedUnitRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.application.ports.WorkerReceivingSessionRepositoryPort;
import com.waregang.receiving_service.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class ReceivingProcessService {

    private static final String WORKER_ID = "worker_id";

    private final ApplicationEventPublisher eventPublisher;

    @Qualifier("workerReceivingSessionJpaRepoAdapter")
    private final WorkerReceivingSessionRepositoryPort workerSessionRepository;
    private final ReceivedUnitRepositoryPort receivedUnitRepository;
    private final ReceivedContentRepositoryPort receivedContentRepository;

    private final GoodsReceiptService goodsReceiptService;
    private final AsnPort asnInfoProvider;

    @Transactional
    public JoinReceivingResponse joinReceiving(UserPrincipal worker, UUID receiptId) {
        if (workerSessionRepository.existsByWorkerIdAndStatus(worker.id(), WorkerReceivingSessionStatus.IN_PROCESS))
            throw AppException.of(ReceivingErrorCode.WORKER_ALREADY_JOINED);

        GoodsReceipt receipt = goodsReceiptService.findReceiptByIdWithLock(receiptId);
        receipt.ensureAvailableForJoin(worker);

        AsnInfo asn = asnInfoProvider.getAsnInfoById(receipt.getInboundDeliveryId());

        var newSession = WorkerReceivingSession.createWithBundledWorker(
                worker,
                receipt.getId(),
                asn.receivingMode(),
                asn.id()
        );

        WorkerReceivingSession savedSession = workerSessionRepository.save(newSession);

        return new JoinReceivingResponse(savedSession.getId());
    }

    @Transactional
    public ScanHandlingUnitResponse scanHandlingUnit(
            ScanHandlingUnitRequest scanRequest,
            UserPrincipal worker
    ) {
        WorkerReceivingSession session = findActiveSessionByWorkerIdWithLock(worker.id());
        session.ensureAvailableForHandlingUnitScan();

        ReceivedUnit unit = ReceivedUnit.create(
                scanRequest.lpn(),
                session.getCurrentUnitId(),
                session.getId(),
                session.getReceiptId()
        );
  
        receivedUnitRepository.save(unit);

        session.navigateToUnit(unit.getId(), unit.getLpn());
        workerSessionRepository.update(session);

        return new ScanHandlingUnitResponse(session.getCurrentUnitLpnPath());
    }

    @Transactional
    public void scanContent(
            ScanContentRequest scanRequest,
            UserPrincipal worker
    ) {
        WorkerReceivingSession session = findActiveSessionByWorkerIdWithLock(worker.id());
        session.ensureAvailableForContentScan();

        ReceivedContent content = ReceivedContent.create(
                scanRequest.sku(),
                scanRequest.quantity(),
                session.getCurrentUnitId()
        );

        receivedContentRepository.save(content);
    }

    @Transactional
    public NavigationBackResponse getBackToPreviousUnit(UserPrincipal worker) {
        WorkerReceivingSession session = findActiveSessionByWorkerIdWithLock(worker.id());

        UUID parentUnitId = receivedUnitRepository.findById(session.getCurrentUnitId())
                .map(ReceivedUnit::getParentUnitId)
                .orElse(null);

        session.navigateBack(parentUnitId);

        workerSessionRepository.update(session);

        return new NavigationBackResponse(session.getCurrentUnitLpnPath());
    }

    @Transactional
    public void completeWorkerSession(UserPrincipal worker) {
        WorkerReceivingSession session = findActiveSessionByWorkerIdWithLock(worker.id());

        session.complete();

        workerSessionRepository.update(session);

        session.pullDomainEvents().forEach(eventPublisher::publishEvent);
    }

    @Transactional(readOnly = true)
    public LpnInAsnResponse checkIfLpnInAsn(UserPrincipal worker, String lpn) {
        try {
            WorkerReceivingSession workerSession = findActiveSessionByWorkerId(worker.id());

            asnInfoProvider.validateScannedHuAgainstAsn(lpn, workerSession.getInboundDeliveryId());

            return new LpnInAsnResponse(lpn, true);

        } catch (AppException e) {
            if (e.getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN)
                return new LpnInAsnResponse(lpn, false);
            else
                throw e;
        }
    }

    @Transactional(readOnly = true)
    public SkuInAsnResponse checkIfSkuInAsn(UserPrincipal worker, String sku) {
        try {
            WorkerReceivingSession workerSession = findActiveSessionByWorkerId(worker.id());

            asnInfoProvider.validateScannedContentAgainstAsn(sku, workerSession.getInboundDeliveryId());

            return new SkuInAsnResponse(sku, true);

        } catch (AppException e) {
            if (e.getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN)
                return new SkuInAsnResponse(sku, false);
            else
                throw e;
        }
    }

    @Transactional(readOnly = true)
    public WorkerReceivingSessionResponse getCurrentSession(UUID workerId) {
        WorkerReceivingSession session = findActiveSessionByWorkerId(workerId);
        return new WorkerReceivingSessionResponse(
                session.getId(),
                session.getWorkerId(),
                session.getReceiptId(),
                session.getInboundDeliveryId(),
                session.getStatus(),
                session.getReceivingMode(),
                session.getCurrentUnitLpnPath(),
                session.getCurrentUnitId()
        );
    }

    @Transactional(readOnly = true)
    public WorkerStatisticsResponse getWorkerStatistics(UUID workerId, java.time.LocalDate date) {
        Instant startOfDay = date.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endOfDay = date.atTime(java.time.LocalTime.MAX).toInstant(ZoneOffset.UTC);

        long receiptsCount = workerSessionRepository.countCompletedReceiptsByWorkerId(workerId, startOfDay, endOfDay);
        long unitsScannedCount = receivedUnitRepository.countUnitsScannedByWorkerId(workerId, startOfDay, endOfDay);

        return new WorkerStatisticsResponse(receiptsCount, unitsScannedCount);
    }

    private WorkerReceivingSession findActiveSessionByWorkerIdWithLock(UUID workerId) {
        WorkerReceivingSession workerSession = workerSessionRepository
                .findByWorkerIdWithLock(workerId)
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.WORKER_SESSION_NOT_FOUND)
                        .with(WORKER_ID, workerId)
                );
        if (workerSession.getStatus() != WorkerReceivingSessionStatus.IN_PROCESS)
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with(WORKER_ID, workerId)
                    .with("actual_status", workerSession.getStatus())
                    .with("expected_status", WorkerReceivingSessionStatus.IN_PROCESS);

        return workerSession;
    }

    private WorkerReceivingSession findActiveSessionByWorkerId(UUID workerId) {
        WorkerReceivingSession workerSession = workerSessionRepository
                .findByWorkerId(workerId)
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.WORKER_SESSION_NOT_FOUND)
                        .with(WORKER_ID, workerId)
                );
        if (workerSession.getStatus() != WorkerReceivingSessionStatus.IN_PROCESS)
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with(WORKER_ID, workerId)
                    .with("actual_status", workerSession.getStatus())
                    .with("expected_status", WorkerReceivingSessionStatus.IN_PROCESS);

        return workerSession;
    }
}