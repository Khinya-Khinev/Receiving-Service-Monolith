package com.waregang.receiving_service.receivingprocess.command.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receivingprocess.dto.AsnInfo;
import com.waregang.receiving_service.receivingprocess.AsnReceivingPort;
import com.waregang.receiving_service.receivingprocess.event.ClosedGoodsReceiptEvent;
import com.waregang.receiving_service.receivingprocess.event.OpenedGoodsReceiptEvent;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingResult;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_repositories.WorkerReceivingSessionRepositoryJpa;
import com.waregang.receiving_service.test_utils.mothers.GoodsReceiptMother;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoodsReceiptCommandServiceTest {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String ASN_NUMBER = "ASN-123";
    private static final String GATE_NUMBER = "GATE-01";
    private static final UUID MANAGER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock private AsnReceivingPort asnReceivingPort;
    @Mock private GoodsReceiptRepositoryJpa goodsReceiptRepositoryJpa;
    @Mock private WorkerReceivingSessionRepositoryJpa workerSessionRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private GoodsReceiptCommandService commandService;

    @Test
    void startReceiving_validCommand_createsReceiptAndPublishesOpenedEvent() {
        StartReceivingCommand command = new StartReceivingCommand(
                ASN_NUMBER,
                GATE_NUMBER,
                ReceivingMode.ASN_MATCHING,
                MANAGER_ID,
                WAREHOUSE_ID
        );
        AsnInfo asnInfo = new AsnInfo(UUID.randomUUID(), WAREHOUSE_ID, ReceivingMode.ASN_MATCHING, ASN_NUMBER);
        when(asnReceivingPort.findAndMarkAsArrived(ASN_NUMBER, WAREHOUSE_ID)).thenReturn(asnInfo);

        StartReceivingResult result = commandService.startReceiving(command);

        assertThat(result).isNotNull();
        assertThat(result.receiptId()).isNotNull();
        assertThat(result.mode()).isEqualTo(ReceivingMode.ASN_MATCHING);
        verify(goodsReceiptRepositoryJpa).save(any(GoodsReceiptJpa.class));
        verify(eventPublisher).publishEvent(any(OpenedGoodsReceiptEvent.class));
    }

    @Test
    void closeReceiving_validOpenReceiptWithoutWorkers_closesReceiptAndPublishesClosedEvent() {
        UUID receiptId = UUID.randomUUID();
        GoodsReceiptJpa receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), MANAGER_ID);
        when(goodsReceiptRepositoryJpa.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));
        when(workerSessionRepository.existsByReceiptIdAndStatus(receiptId, WorkerReceivingSessionStatus.IN_PROCESS))
                .thenReturn(false);

        commandService.closeReceiving(new CloseReceivingCommand(receiptId, MANAGER_ID));

        assertThat(receipt.getStatus()).isEqualTo(GoodsReceiptStatus.CLOSED);
        verify(asnReceivingPort).closeAsn(receipt.getAsnId());
        verify(goodsReceiptRepositoryJpa).save(receipt);
        verify(asnReceivingPort).closeAsn(receipt.getAsnId());
        verify(goodsReceiptRepositoryJpa).save(receipt);
        verify(eventPublisher).publishEvent(any(ClosedGoodsReceiptEvent.class));
    }

    @Test
    void closeReceiving_nonExistentReceipt_throwsAppException() {
        UUID receiptId = UUID.randomUUID();
        when(goodsReceiptRepositoryJpa.findWithLockById(receiptId)).thenReturn(Optional.empty());

        CloseReceivingCommand command = new CloseReceivingCommand(receiptId, MANAGER_ID);

        assertThatThrownBy(() -> commandService.closeReceiving(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_NOT_FOUND);

        verifyNoInteractions(asnReceivingPort);
    }

    @Test
    void closeReceiving_receiptNotInOpenStatus_throwsAppException() {
        UUID receiptId = UUID.randomUUID();
        GoodsReceiptJpa receipt = GoodsReceiptMother.closedReceipt(UUID.randomUUID());
        when(goodsReceiptRepositoryJpa.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));

        CloseReceivingCommand command = new CloseReceivingCommand(receiptId, MANAGER_ID);

        assertThatThrownBy(() -> commandService.closeReceiving(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_INVALID_STATE);

        verifyNoInteractions(asnReceivingPort);
    }

    @Test
    void closeReceiving_workersJoinedReceipt_throwsAppException() {
        UUID receiptId = UUID.randomUUID();
        GoodsReceiptJpa receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), MANAGER_ID);
        when(goodsReceiptRepositoryJpa.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));
        when(workerSessionRepository.existsByReceiptIdAndStatus(receiptId, WorkerReceivingSessionStatus.IN_PROCESS))
                .thenReturn(true);

        CloseReceivingCommand command = new CloseReceivingCommand(receiptId, MANAGER_ID);

        assertThatThrownBy(() -> commandService.closeReceiving(command))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_INVALID_STATE);

        verifyNoInteractions(asnReceivingPort);
    }
}
