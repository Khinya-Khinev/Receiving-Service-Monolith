package com.waregang.receiving_service.receivingprocess.internal.command.scanning;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.receivingprocess.dto.AsnInfo;
import com.waregang.receiving_service.receivingprocess.AsnReceivingPort;
import com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.ReceivedContentJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.ReceivedUnitJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.ReceivedContentRepositoryJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.ReceivedUnitRepositoryJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.WorkerReceivingSessionRepositoryJpa;
import com.waregang.receiving_service.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@RequiredArgsConstructor
@Service
public class ReceivingProcessCommandService {

    private static final String WORKER_ID = "worker_id";
    private static final String RECEIPT_ID = "receipt_id";

    private final AsnReceivingPort asnInfoPort;
    private final ApplicationEventPublisher eventPublisher;

    private final WorkerReceivingSessionRepositoryJpa workerSessionRepository;
    private final ReceivedUnitRepositoryJpa receivedUnitRepository;
    private final ReceivedContentRepositoryJpa receivedContentRepository;
    private final GoodsReceiptRepositoryJpa goodsReceiptRepository;

    @Transactional
    public UUID joinReceiving(JoinReceivingCommand command) {
        if (workerSessionRepository.existsByWorkerIdAndStatus(
                command.worker().id(), WorkerReceivingSessionStatus.IN_PROCESS)) {
            throw AppException.of(ReceivingErrorCode.WORKER_ALREADY_JOINED);
        }

        GoodsReceiptJpa receipt = goodsReceiptRepository.findWithLockById(command.receiptId())
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.RECEIPT_NOT_FOUND)
                        .with(RECEIPT_ID, command.receiptId()));
        receipt.ensureAvailableForJoin(command.worker());

        AsnInfo asn = asnInfoPort.getAsnInfoById(receipt.getAsnId());

        var newSession = WorkerReceivingSessionJpa.createWithBundledWorker(
                command.worker(),
                receipt.getId(),
                asn.receivingMode(),
                asn.id()
        );

        WorkerReceivingSessionJpa savedSession = workerSessionRepository.save(newSession);

        return savedSession.getId();
    }

    @Transactional
    public String scanHandlingUnit(ScanHandlingUnitCommand command) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(command.worker().id());
        session.ensureAvailableForHandlingUnitScan();

        UUID currentUnitId = session.getCurrentUnitId();
        ReceivedUnitJpa parentUnit = currentUnitId != null
                ? receivedUnitRepository.getReferenceById(currentUnitId)
                : null;

        ReceivedUnitJpa unit = ReceivedUnitJpa.create(
                command.lpn(),
                parentUnit,
                session.getId(),
                session.getReceiptId()
        );

        receivedUnitRepository.save(unit);

        session.navigateToUnit(unit.getId(), unit.getLpn());
        workerSessionRepository.save(session);

        return session.getCurrentUnitLpnPath();
    }

    @Transactional
    public void scanContent(ScanContentCommand command) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(command.worker().id());
        session.ensureAvailableForContentScan();

        UUID currentUnitId = java.util.Objects.requireNonNull(session.getCurrentUnitId());
        ReceivedUnitJpa containerUnit = receivedUnitRepository.getReferenceById(currentUnitId);

        ReceivedContentJpa content = ReceivedContentJpa.create(
                command.sku(),
                command.quantity(),
                containerUnit
        );

        receivedContentRepository.save(content);
    }

    @Transactional
    public @Nullable String getBackToPreviousUnit(UserPrincipal worker) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(worker.id());

        UUID currentUnitId = session.getCurrentUnitId();
        UUID parentUnitId = currentUnitId != null
                ? receivedUnitRepository.findById(currentUnitId)
                        .map(ReceivedUnitJpa::getParentUnitId)
                        .orElse(null)
                : null;

        session.navigateBack(parentUnitId);

        workerSessionRepository.save(session);

        return session.getCurrentUnitLpnPath();
    }

    @Transactional
    public void completeWorkerSession(UserPrincipal worker) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(worker.id());

        session.complete();

        workerSessionRepository.save(session);

        session.pullDomainEvents().forEach(eventPublisher::publishEvent);
    }

    private WorkerReceivingSessionJpa findActiveSessionByWorkerIdWithLock(UUID workerId) {
        WorkerReceivingSessionJpa workerSession = workerSessionRepository
                .findWithLockByWorkerId(workerId)
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.WORKER_SESSION_NOT_FOUND)
                        .with(WORKER_ID, workerId)
                );
        if (workerSession.getStatus() != WorkerReceivingSessionStatus.IN_PROCESS) {
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with(WORKER_ID, workerId)
                    .with("actual_status", workerSession.getStatus())
                    .with("expected_status", WorkerReceivingSessionStatus.IN_PROCESS);
        }

        return workerSession;
    }
}
