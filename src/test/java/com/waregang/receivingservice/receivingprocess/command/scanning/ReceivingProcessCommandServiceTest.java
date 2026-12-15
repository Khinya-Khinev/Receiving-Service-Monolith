package com.waregang.receivingservice.receivingprocess.command.scanning;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.common.dataintegrityexceptions.DatabaseExceptionTranslator;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;
import com.waregang.receivingservice.receivingprocess.AsnReceivingPort;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.receivingprocess.internal.domain.*;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.ReceivedContentRepositoryJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.ReceivedUnitRepositoryJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.WorkerReceivingSessionRepositoryJpa;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.mothers.GoodsReceiptMother;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.testutils.mothers.WorkerSessionMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReceivingProcessCommandServiceTest {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 15L;

    @Mock
    private WorkerReceivingSessionRepositoryJpa workerSessionRepository;
    @Mock
    private ReceivedUnitRepositoryJpa receivedUnitRepository;
    @Mock
    private ReceivedContentRepositoryJpa receivedContentRepository;
    @Mock
    private GoodsReceiptRepositoryJpa goodsReceiptRepository;
    @Mock
    private AsnReceivingPort asnInfoPort;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private DatabaseExceptionTranslator databaseExceptionTranslator;

    @InjectMocks
    private ReceivingProcessCommandService commandService;

    private UserPrincipal worker;
    private UUID receiptId;

    @BeforeEach
    void setUp() {
        worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        receiptId = UUID.randomUUID();
    }

    @Test
    void joinReceiving_workerNotJoined_joinsSuccessfully() {
        GoodsReceiptJpa receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), UUID.randomUUID());
        AsnInfo asnInfo = new AsnInfo(receipt.getAsnId(), WAREHOUSE_ID, ReceivingMode.ASN_MATCHING, "ASN-123");

        when(workerSessionRepository.existsByWorkerIdAndStatus(worker.id(), WorkerReceivingSessionStatus.IN_PROCESS))
                .thenReturn(false);
        when(goodsReceiptRepository.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));
        when(asnInfoPort.getAsnInfoById(receipt.getAsnId())).thenReturn(asnInfo);
        when(workerSessionRepository.saveAndFlush(any(WorkerReceivingSessionJpa.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UUID sessionId = commandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));

        assertThat(sessionId).isNotNull();
        verify(workerSessionRepository).saveAndFlush(any(WorkerReceivingSessionJpa.class));
    }

    @Test
    void joinReceiving_concurrentActiveSessionViolation_translatesDataIntegrityViolation() {
        GoodsReceiptJpa receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), UUID.randomUUID());
        AsnInfo asnInfo = new AsnInfo(receipt.getAsnId(), WAREHOUSE_ID, ReceivingMode.ASN_MATCHING, "ASN-123");
        DataIntegrityViolationException dbException = new DataIntegrityViolationException("uq_worker_active_session");
        AppException translated = AppException.of(ReceivingErrorCode.WORKER_ALREADY_JOINED);

        when(workerSessionRepository.existsByWorkerIdAndStatus(worker.id(), WorkerReceivingSessionStatus.IN_PROCESS))
                .thenReturn(false);
        when(goodsReceiptRepository.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));
        when(asnInfoPort.getAsnInfoById(receipt.getAsnId())).thenReturn(asnInfo);
        when(workerSessionRepository.saveAndFlush(any(WorkerReceivingSessionJpa.class))).thenThrow(dbException);
        when(databaseExceptionTranslator.translate(dbException)).thenReturn(translated);

        JoinReceivingCommand command = new JoinReceivingCommand(worker, receiptId);

        assertThatThrownBy(() -> commandService.joinReceiving(command))
                .isSameAs(translated);

        verify(databaseExceptionTranslator).translate(dbException);
    }

    @Test
    void joinReceiving_workerAlreadyJoined_throwsAppException() {
        when(workerSessionRepository.existsByWorkerIdAndStatus(worker.id(), WorkerReceivingSessionStatus.IN_PROCESS))
                .thenReturn(true);

        JoinReceivingCommand command = new JoinReceivingCommand(worker, receiptId);

        assertThatThrownBy(() -> commandService.joinReceiving(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_ALREADY_JOINED);

        verifyNoInteractions(goodsReceiptRepository);
    }

    @Test
    void joinReceiving_receiptNotFound_throwsAppException() {
        when(workerSessionRepository.existsByWorkerIdAndStatus(worker.id(), WorkerReceivingSessionStatus.IN_PROCESS))
                .thenReturn(false);
        when(goodsReceiptRepository.findWithLockById(receiptId)).thenReturn(Optional.empty());

        JoinReceivingCommand command = new JoinReceivingCommand(worker, receiptId);

        assertThatThrownBy(() -> commandService.joinReceiving(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_NOT_FOUND);
    }

    @Test
    void scanHandlingUnit_activeSession_savesUnitAndNavigatesToIt() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(receiptId, UUID.randomUUID(), worker.id());
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));

        String path = commandService.scanHandlingUnit(new ScanHandlingUnitCommand(LPN, worker));

        assertThat(path).isEqualTo("/" + LPN);
        verify(receivedUnitRepository).saveAndFlush(any(ReceivedUnitJpa.class));
        verify(workerSessionRepository).save(session);
    }

    @Test
    void scanHandlingUnit_duplicateLpnConstraint_translatesDataIntegrityViolationAndNeverUpdatesSession() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(receiptId, UUID.randomUUID(), worker.id());
        DataIntegrityViolationException dbException = new DataIntegrityViolationException("uq_receipt_lpn");
        AppException translated = AppException.of(ReceivingErrorCode.LPN_ALREADY_SCANNED);

        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));
        when(receivedUnitRepository.saveAndFlush(any(ReceivedUnitJpa.class))).thenThrow(dbException);
        when(databaseExceptionTranslator.translate(dbException)).thenReturn(translated);

        ScanHandlingUnitCommand command = new ScanHandlingUnitCommand(LPN, worker);

        assertThatThrownBy(() -> commandService.scanHandlingUnit(command))
                .isSameAs(translated);

        verify(databaseExceptionTranslator).translate(dbException);
        verify(workerSessionRepository, never()).save(any(WorkerReceivingSessionJpa.class));
    }

    @Test
    void scanContent_activeSessionWithUnit_savesContent() {
        UUID unitId = UUID.randomUUID();
        WorkerReceivingSessionJpa session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, UUID.randomUUID(), worker.id(), unitId, "/" + LPN
        );
        ReceivedUnitJpa unitRef = ReceivedUnitJpa.reconstitute(unitId, LPN, null, session.getId(), receiptId);
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));
        when(receivedUnitRepository.getReferenceById(unitId)).thenReturn(unitRef);

        commandService.scanContent(new ScanContentCommand(SKU, QUANTITY, worker));

        verify(receivedContentRepository).save(any(ReceivedContentJpa.class));
    }

    @Test
    void getBackToPreviousUnit_activeSessionWithParent_navigatesBack() {
        UUID currentUnitId = UUID.randomUUID();
        UUID parentUnitId = UUID.randomUUID();
        WorkerReceivingSessionJpa session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, UUID.randomUUID(), worker.id(), currentUnitId, "/PALLET-1/" + LPN
        );
        ReceivedUnitJpa currentUnit = ReceivedUnitJpa.reconstitute(currentUnitId, LPN, parentUnitId, session.getId(), receiptId);

        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));
        when(receivedUnitRepository.findById(currentUnitId)).thenReturn(Optional.of(currentUnit));

        String path = commandService.getBackToPreviousUnit(worker);

        assertThat(path).isEqualTo("/PALLET-1");
        verify(workerSessionRepository).save(session);
    }

    @Test
    void scanHandlingUnit_activeSessionWithParentUnit_linksParentAndNavigates() {
        UUID parentId = UUID.randomUUID();
        WorkerReceivingSessionJpa session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, UUID.randomUUID(), worker.id(), parentId, "/PALLET-1"
        );
        ReceivedUnitJpa parentRef = ReceivedUnitJpa.reconstitute(parentId, "PALLET-1", null, session.getId(), receiptId);
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));
        when(receivedUnitRepository.getReferenceById(parentId)).thenReturn(parentRef);

        String path = commandService.scanHandlingUnit(new ScanHandlingUnitCommand(LPN, worker));

        assertThat(path).isEqualTo("/PALLET-1/" + LPN);
        verify(receivedUnitRepository).getReferenceById(parentId);
        verify(receivedUnitRepository).saveAndFlush(any(ReceivedUnitJpa.class));
    }

    @Test
    void scanHandlingUnit_sessionNotFound_throwsNotFound() {
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.empty());
        ScanHandlingUnitCommand command = new ScanHandlingUnitCommand(LPN, worker);

        assertThatThrownBy(() -> commandService.scanHandlingUnit(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_SESSION_NOT_FOUND);
    }

    @Test
    void scanHandlingUnit_completedSession_throwsInvalidState() {
        WorkerReceivingSessionJpa completed = WorkerSessionMother.newWorkerSession(receiptId, UUID.randomUUID(), worker.id());
        completed.complete();
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(completed));
        ScanHandlingUnitCommand command = new ScanHandlingUnitCommand(LPN, worker);

        assertThatThrownBy(() -> commandService.scanHandlingUnit(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_SESSION_INVALID_STATE);
    }

    @Test
    void completeWorkerSession_activeSession_completesSession() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, UUID.randomUUID(), worker.id(), UUID.randomUUID(), "/" + LPN
        );
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));

        commandService.completeWorkerSession(worker);

        assertThat(session.getStatus()).isEqualTo(WorkerReceivingSessionStatus.COMPLETED);
        verify(workerSessionRepository).save(session);
    }

    @Test
    void scanAndValidateHandlingUnit_validLpnInAsn_validatesAndSavesUnit() {
        UUID asnId = UUID.randomUUID();
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(receiptId, asnId, worker.id());
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));

        String path = commandService.scanAndValidateHandlingUnit(new ScanHandlingUnitCommand(LPN, worker));

        assertThat(path).isEqualTo("/" + LPN);
        verify(asnInfoPort).validateLpnAgainstAsn(LPN, asnId);
        verify(receivedUnitRepository).saveAndFlush(any(ReceivedUnitJpa.class));
    }

    @Test
    void scanAndValidateHandlingUnit_lpnNotInAsn_throwsAndNeverSavesUnit() {
        UUID asnId = UUID.randomUUID();
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(receiptId, asnId, worker.id());
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));
        doThrow(AppException.of(AsnErrorCode.LPN_NOT_IN_ASN)).when(asnInfoPort).validateLpnAgainstAsn(LPN, asnId);
        ScanHandlingUnitCommand command = new ScanHandlingUnitCommand(LPN, worker);

        assertThatThrownBy(() -> commandService.scanAndValidateHandlingUnit(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.LPN_NOT_IN_ASN);

        verifyNoInteractions(receivedUnitRepository);
    }

    @Test
    void scanAndValidateContent_validSkuInAsn_validatesAndSavesContent() {
        UUID asnId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        WorkerReceivingSessionJpa session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, asnId, worker.id(), unitId, "/" + LPN
        );
        ReceivedUnitJpa unitRef = ReceivedUnitJpa.reconstitute(unitId, LPN, null, session.getId(), receiptId);
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));
        when(receivedUnitRepository.getReferenceById(unitId)).thenReturn(unitRef);

        commandService.scanAndValidateContent(new ScanContentCommand(SKU, QUANTITY, worker));

        verify(asnInfoPort).validateSkuAgainstAsn(SKU, asnId);
        verify(receivedContentRepository).save(any(ReceivedContentJpa.class));
    }

    @Test
    void scanAndValidateContent_skuNotInAsn_throwsAndNeverSavesContent() {
        UUID asnId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        WorkerReceivingSessionJpa session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, asnId, worker.id(), unitId, "/" + LPN
        );
        when(workerSessionRepository.findWithLockByWorkerId(worker.id())).thenReturn(Optional.of(session));
        doThrow(AppException.of(AsnErrorCode.SKU_NOT_IN_ASN)).when(asnInfoPort).validateSkuAgainstAsn(SKU, asnId);
        ScanContentCommand command = new ScanContentCommand(SKU, QUANTITY, worker);

        assertThatThrownBy(() -> commandService.scanAndValidateContent(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN);

        verifyNoInteractions(receivedContentRepository);
    }
}
