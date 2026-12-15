package com.waregang.receivingservice.receivingprocess.internal.command.scanning;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;
import com.waregang.receivingservice.receivingprocess.AsnReceivingPort;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivedContentJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivedUnitJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.ReceivedContentRepositoryJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.ReceivedUnitRepositoryJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.WorkerReceivingSessionRepositoryJpa;
import com.waregang.receivingservice.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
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
    private final DatabaseExceptionTranslator databaseExceptionTranslator;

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

        try {
            WorkerReceivingSessionJpa savedSession = workerSessionRepository.saveAndFlush(newSession);
            return savedSession.getId();
        } catch (DataIntegrityViolationException e) {
            throw databaseExceptionTranslator.translate(e);
        }
    }

    @Transactional
    public String scanHandlingUnit(ScanHandlingUnitCommand command) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(command.worker().id());
        session.ensureAvailableForHandlingUnitScan();
        return saveHandlingUnit(session, command.lpn());
    }

    @Transactional
    public String scanAndValidateHandlingUnit(ScanHandlingUnitCommand command) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(command.worker().id());
        session.ensureAvailableForHandlingUnitScan();
        asnInfoPort.validateLpnAgainstAsn(command.lpn(), session.getAsnId());
        return saveHandlingUnit(session, command.lpn());
    }

    @Transactional
    public void scanContent(ScanContentCommand command) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(command.worker().id());
        session.ensureAvailableForContentScan();
        saveContent(session, command.sku(), command.quantity());
    }

    @Transactional
    public void scanAndValidateContent(ScanContentCommand command) {
        WorkerReceivingSessionJpa session = findActiveSessionByWorkerIdWithLock(command.worker().id());
        session.ensureAvailableForContentScan();
        asnInfoPort.validateSkuAgainstAsn(command.sku(), session.getAsnId());
        saveContent(session, command.sku(), command.quantity());
    }

    private String saveHandlingUnit(WorkerReceivingSessionJpa session, String lpn) {
        UUID currentUnitId = session.getCurrentUnitId();
        ReceivedUnitJpa parentUnit = currentUnitId != null
                ? receivedUnitRepository.getReferenceById(currentUnitId)
                : null;

        ReceivedUnitJpa unit = ReceivedUnitJpa.create(
                lpn,
                parentUnit,
                session.getId(),
                session.getReceiptId()
        );

        try {
            receivedUnitRepository.saveAndFlush(unit);
        } catch (DataIntegrityViolationException e) {
            throw databaseExceptionTranslator.translate(e);
        }

        session.navigateToUnit(unit.getId(), unit.getLpn());
        workerSessionRepository.save(session);

        return session.getCurrentUnitLpnPath();
    }

    private void saveContent(WorkerReceivingSessionJpa session, String sku, Long quantity) {
        UUID currentUnitId = java.util.Objects.requireNonNull(session.getCurrentUnitId());
        ReceivedUnitJpa containerUnit = receivedUnitRepository.getReferenceById(currentUnitId);

        ReceivedContentJpa content = ReceivedContentJpa.create(
                sku,
                quantity,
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
