package com.waregang.receiving_service.receiving_process.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.receiving_process.AsnInfo;
import com.waregang.receiving_service.receiving_process.AsnPort;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receiving_process.internal.api.dto.JoinReceivingResponse;
import com.waregang.receiving_service.receiving_process.internal.api.dto.ScanContentRequest;
import com.waregang.receiving_service.receiving_process.internal.api.dto.ScanContentResponse;
import com.waregang.receiving_service.receiving_process.internal.api.dto.ScanHandlingUnitRequest;
import com.waregang.receiving_service.receiving_process.internal.api.dto.ScanHandlingUnitResponse;
import com.waregang.receiving_service.receiving_process.internal.application.GoodsReceiptService;
import com.waregang.receiving_service.receiving_process.internal.application.ReceivingProcessService;
import com.waregang.receiving_service.receiving_process.internal.application.ports.ReceivedContentRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.application.ports.ReceivedUnitRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.application.ports.WorkerReceivingSessionRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.domain.model.GoodsReceipt;
import com.waregang.receiving_service.receiving_process.internal.domain.model.ReceivedContent;
import com.waregang.receiving_service.receiving_process.internal.domain.model.ReceivedUnit;
import com.waregang.receiving_service.receiving_process.internal.domain.model.WorkerReceivingSession;
import com.waregang.receiving_service.receiving_process.internal.domain.model.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.test_utils.mothers.GoodsReceiptMother;
import com.waregang.receiving_service.test_utils.mothers.UserPrincipalMother;
import com.waregang.receiving_service.test_utils.mothers.WorkerSessionMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReceivingProcessServiceTest {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 15L;

    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private WorkerReceivingSessionRepositoryPort workerSessionRepository;
    @Mock private ReceivedUnitRepositoryPort receivedUnitRepository;
    @Mock private ReceivedContentRepositoryPort receivedContentRepository;
    @Mock private GoodsReceiptService goodsReceiptService;
    @Mock private AsnPort asnInfoProvider;

    @InjectMocks private ReceivingProcessService receivingProcessService;

    private UserPrincipal worker;
    private UUID receiptId;

    @BeforeEach
    void setUp() {
        worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        receiptId = UUID.randomUUID();
    }

    @Test
    void joinReceiving_workerNotJoined_joinsSuccessfully() {
        GoodsReceipt receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), UUID.randomUUID());
        AsnInfo asnInfo = new AsnInfo(receipt.getInboundDeliveryId(), WAREHOUSE_ID, ReceivingMode.ASN_MATCHING, "ASN-123");

        when(workerSessionRepository.existsByWorkerIdAndStatus(worker.id(), WorkerReceivingSessionStatus.IN_PROCESS)).thenReturn(false);
        when(goodsReceiptService.findReceiptByIdWithLock(receiptId)).thenReturn(receipt);
        when(asnInfoProvider.getAsnInfoById(receipt.getInboundDeliveryId())).thenReturn(asnInfo);
        when(workerSessionRepository.save(any(WorkerReceivingSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        JoinReceivingResponse response = receivingProcessService.joinReceiving(worker, receiptId);

        assertThat(response).isNotNull();
        assertThat(response.workerSessionId()).isNotNull();
        verify(workerSessionRepository).save(any(WorkerReceivingSession.class));
    }

    @Test
    void joinReceiving_workerAlreadyJoined_throwsAppException() {
        when(workerSessionRepository.existsByWorkerIdAndStatus(worker.id(), WorkerReceivingSessionStatus.IN_PROCESS)).thenReturn(true);

        assertThatThrownBy(() -> receivingProcessService.joinReceiving(worker, receiptId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_ALREADY_JOINED);

        verifyNoInteractions(goodsReceiptService);
    }

    @Test
    void scanHandlingUnit_activeSession_savesUnitAndNavigatesToIt() {
        WorkerReceivingSession session = WorkerSessionMother.newWorkerSession(receiptId, UUID.randomUUID(), worker.id());
        when(workerSessionRepository.findByWorkerIdWithLock(worker.id())).thenReturn(Optional.of(session));

        ScanHandlingUnitResponse response = receivingProcessService.scanHandlingUnit(new ScanHandlingUnitRequest(LPN), worker);

        assertThat(response.currentUnitHierarchyPath()).isEqualTo("/" + LPN);
        verify(receivedUnitRepository).save(any(ReceivedUnit.class));
        verify(workerSessionRepository).update(session);
    }

    @Test
    void scanContent_activeSessionWithUnit_savesContent() {
        WorkerReceivingSession session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, UUID.randomUUID(), worker.id(), UUID.randomUUID(), "/" + LPN
        );
        when(workerSessionRepository.findByWorkerIdWithLock(worker.id()))
                .thenReturn(Optional.of(session));

        ScanContentResponse response = receivingProcessService.scanContent(new ScanContentRequest(SKU, QUANTITY), worker);

        assertThat(response).isNotNull();
        verify(receivedContentRepository).save(any(ReceivedContent.class));
    }

    @Test
    void completeWorkerSession_activeSession_completesSession() {
        WorkerReceivingSession session = WorkerSessionMother.sessionFocusedOnUnit(
                receiptId, UUID.randomUUID(), worker.id(), UUID.randomUUID(), "/" + LPN
        );
        when(workerSessionRepository.findByWorkerIdWithLock(worker.id())).thenReturn(Optional.of(session));

        receivingProcessService.completeWorkerSession(worker);

        assertThat(session.getStatus()).isEqualTo(WorkerReceivingSessionStatus.COMPLETED);
        verify(workerSessionRepository).update(session);
    }
}
