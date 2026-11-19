package com.waregang.receiving_service.receiving_process.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.receiving_process.AsnInfo;
import com.waregang.receiving_service.receiving_process.AsnPort;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receiving_process.internal.api.dto.StartReceivingRequest;
import com.waregang.receiving_service.receiving_process.internal.api.dto.StartReceivingResponse;
import com.waregang.receiving_service.receiving_process.internal.application.GoodsReceiptService;
import com.waregang.receiving_service.receiving_process.internal.application.ports.GoodsReceiptRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.application.ports.ReceivedUnitRepositoryPort;
import com.waregang.receiving_service.receiving_process.internal.application.ports.WorkerReceivingSessionRepositoryPort;
import com.waregang.receiving_service.receiving_process.ClosedGoodsReceiptEvent;
import com.waregang.receiving_service.receiving_process.internal.domain.event.OpenedGoodsReceiptEvent;
import com.waregang.receiving_service.receiving_process.internal.domain.model.GoodsReceipt;
import com.waregang.receiving_service.receiving_process.internal.domain.model.GoodsReceiptStatus;
import com.waregang.receiving_service.receiving_process.internal.domain.model.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.test_utils.mothers.GoodsReceiptMother;
import com.waregang.receiving_service.test_utils.mothers.UserPrincipalMother;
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
class GoodsReceiptServiceTest {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String ASN_NUMBER = "ASN-123";
    private static final String GATE_NUMBER = "GATE-01";

    @Mock private AsnPort asnPort;
    @Mock private GoodsReceiptRepositoryPort goodsReceiptRepositoryPort;
    @Mock private WorkerReceivingSessionRepositoryPort workerSessionRepository;
    @Mock private ReceivedUnitRepositoryPort receivedUnitRepositoryPort;
    @Mock private ApplicationEventPublisher eventPublisher;

    @InjectMocks private GoodsReceiptService goodsReceiptService;

    private UserPrincipal manager;

    @BeforeEach
    void setUp() {
        manager = UserPrincipalMother.manager(WAREHOUSE_ID);
    }

    @Test
    void startReceiving_validRequest_createsReceiptAndPublishesOpenedEvent() {
        StartReceivingRequest request = new StartReceivingRequest(ASN_NUMBER, GATE_NUMBER, ReceivingMode.ASN_MATCHING);
        AsnInfo asnInfo = new AsnInfo(UUID.randomUUID(), WAREHOUSE_ID, ReceivingMode.ASN_MATCHING, ASN_NUMBER);
        when(asnPort.findAndMarkAsArrived(ASN_NUMBER, manager.warehouseId())).thenReturn(asnInfo);

        StartReceivingResponse response = goodsReceiptService.startReceiving(request, manager);

        assertThat(response).isNotNull();
        assertThat(response.mode()).isEqualTo(ReceivingMode.ASN_MATCHING);
        verify(goodsReceiptRepositoryPort).save(any(GoodsReceipt.class));
        verify(eventPublisher).publishEvent(any(OpenedGoodsReceiptEvent.class));
    }

    @Test
    void closeReceiving_validOpenReceiptWithoutWorkers_closesReceiptAndPublishesClosedEvent() {
        UUID receiptId = UUID.randomUUID();
        GoodsReceipt receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), manager.id());
        when(goodsReceiptRepositoryPort.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));
        when(workerSessionRepository.existsByReceiptIdAndStatus(receiptId, WorkerReceivingSessionStatus.IN_PROCESS)).thenReturn(false);

        goodsReceiptService.closeReceiving(manager, receiptId);

        assertThat(receipt.getStatus()).isEqualTo(GoodsReceiptStatus.CLOSED);
        verify(asnPort).closeAsn(receipt.getInboundDeliveryId());
        verify(goodsReceiptRepositoryPort).update(receipt);
        verify(eventPublisher).publishEvent(any(ClosedGoodsReceiptEvent.class));
    }

    @Test
    void closeReceiving_nonExistentReceipt_throwsAppException() {
        UUID receiptId = UUID.randomUUID();
        when(goodsReceiptRepositoryPort.findWithLockById(receiptId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> goodsReceiptService.closeReceiving(manager, receiptId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_NOT_FOUND);

        verifyNoInteractions(asnPort);
    }

    @Test
    void closeReceiving_receiptNotInOpenStatus_throwsAppException() {
        UUID receiptId = UUID.randomUUID();
        GoodsReceipt receipt = GoodsReceiptMother.closedReceipt(UUID.randomUUID());
        when(goodsReceiptRepositoryPort.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));

        assertThatThrownBy(() -> goodsReceiptService.closeReceiving(manager, receiptId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_INVALID_STATE);

        verifyNoInteractions(asnPort);
    }

    @Test
    void closeReceiving_workersJoinedReceipt_throwsAppException() {
        UUID receiptId = UUID.randomUUID();
        GoodsReceipt receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), manager.id());
        when(goodsReceiptRepositoryPort.findWithLockById(receiptId)).thenReturn(Optional.of(receipt));
        when(workerSessionRepository.existsByReceiptIdAndStatus(receiptId, WorkerReceivingSessionStatus.IN_PROCESS)).thenReturn(true);

        assertThatThrownBy(() -> goodsReceiptService.closeReceiving(manager, receiptId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_INVALID_STATE);

        verifyNoInteractions(asnPort);
    }
}
