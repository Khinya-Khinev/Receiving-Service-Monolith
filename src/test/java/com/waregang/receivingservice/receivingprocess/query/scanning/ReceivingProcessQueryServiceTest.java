package com.waregang.receivingservice.receivingprocess.query.scanning;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.AsnReceivingPort;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedContentStructureDto;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedUnitStructureDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.ReceivedContentQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.ReceivedUnitQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.WorkerSessionQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.ReceivingQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.*;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReceivingProcessQueryServiceTest {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";

    @Mock
    private AsnReceivingPort asnInfoPort;
    @Mock
    private WorkerSessionQueryRepository workerSessionQueryRepository;
    @Mock
    private GoodsReceiptQueryRepository goodsReceiptQueryRepository;
    @Mock
    private ReceivedUnitQueryRepository receivedUnitQueryRepository;
    @Mock
    private ReceivedContentQueryRepository receivedContentQueryRepository;

    @InjectMocks
    private ReceivingQueryService queryService;

    private UserPrincipal worker;
    private UUID asnId;

    @BeforeEach
    void setUp() {
        worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        asnId = UUID.randomUUID();
    }

    @Test
    void checkIfLpnInAsn_validLpn_doesNotThrow() {
        when(workerSessionQueryRepository.findValidationByWorkerId(worker.id()))
                .thenReturn(Optional.of(new WorkerSessionValidationProjection(asnId, WorkerReceivingSessionStatus.IN_PROCESS)));
        doNothing().when(asnInfoPort).validateLpnAgainstAsn(LPN, asnId);

        queryService.checkIfLpnInAsn(worker, LPN);
    }

    @Test
    void checkIfLpnInAsn_notInAsn_throwsSkuNotInAsn() {
        when(workerSessionQueryRepository.findValidationByWorkerId(worker.id()))
                .thenReturn(Optional.of(new WorkerSessionValidationProjection(asnId, WorkerReceivingSessionStatus.IN_PROCESS)));
        doThrow(AppException.of(AsnErrorCode.SKU_NOT_IN_ASN)).when(asnInfoPort).validateLpnAgainstAsn(LPN, asnId);

        assertThatThrownBy(() -> queryService.checkIfLpnInAsn(worker, LPN))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN);
    }

    @Test
    void checkIfLpnInAsn_otherAppException_rethrows() {
        when(workerSessionQueryRepository.findValidationByWorkerId(worker.id()))
                .thenReturn(Optional.of(new WorkerSessionValidationProjection(asnId, WorkerReceivingSessionStatus.IN_PROCESS)));
        doThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND)).when(asnInfoPort).validateLpnAgainstAsn(LPN, asnId);

        assertThatThrownBy(() -> queryService.checkIfLpnInAsn(worker, LPN))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void checkIfSkuInAsn_validSku_doesNotThrow() {
        when(workerSessionQueryRepository.findValidationByWorkerId(worker.id()))
                .thenReturn(Optional.of(new WorkerSessionValidationProjection(asnId, WorkerReceivingSessionStatus.IN_PROCESS)));
        doNothing().when(asnInfoPort).validateSkuAgainstAsn(SKU, asnId);

        queryService.checkIfSkuInAsn(worker, SKU);
    }

    @Test
    void checkIfSkuInAsn_notInAsn_throwsSkuNotInAsn() {
        when(workerSessionQueryRepository.findValidationByWorkerId(worker.id()))
                .thenReturn(Optional.of(new WorkerSessionValidationProjection(asnId, WorkerReceivingSessionStatus.IN_PROCESS)));
        doThrow(AppException.of(AsnErrorCode.SKU_NOT_IN_ASN)).when(asnInfoPort).validateSkuAgainstAsn(SKU, asnId);

        assertThatThrownBy(() -> queryService.checkIfSkuInAsn(worker, SKU))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN);
    }

    @Test
    void checkIfSkuInAsn_otherAppException_rethrows() {
        when(workerSessionQueryRepository.findValidationByWorkerId(worker.id()))
                .thenReturn(Optional.of(new WorkerSessionValidationProjection(asnId, WorkerReceivingSessionStatus.IN_PROCESS)));
        doThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND)).when(asnInfoPort).validateSkuAgainstAsn(SKU, asnId);

        assertThatThrownBy(() -> queryService.checkIfSkuInAsn(worker, SKU))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void checkIfLpnInAsn_sessionNotFound_throwsNotFound() {
        when(workerSessionQueryRepository.findValidationByWorkerId(worker.id())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.checkIfLpnInAsn(worker, LPN))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_SESSION_NOT_FOUND);
    }

    @Test
    void getCurrentSession_activeSession_returnsProjection() {
        WorkerSessionProjection active = new WorkerSessionProjection(
                UUID.randomUUID(), worker.id(), UUID.randomUUID(), asnId,
                WorkerReceivingSessionStatus.IN_PROCESS, ReceivingMode.ASN_MATCHING, "/LPN-001", UUID.randomUUID()
        );
        when(workerSessionQueryRepository.findSessionByWorkerId(worker.id())).thenReturn(Optional.of(active));

        assertThat(queryService.getCurrentSession(worker.id())).isEqualTo(active);
    }

    @Test
    void getCurrentSession_notFound_throwsNotFound() {
        when(workerSessionQueryRepository.findSessionByWorkerId(worker.id())).thenReturn(Optional.empty());

        UUID workerId = worker.id();

        assertThatThrownBy(() -> queryService.getCurrentSession(workerId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_SESSION_NOT_FOUND);
    }

    @Test
    void getCurrentSession_completedSession_throwsInvalidState() {
        WorkerSessionProjection completed = new WorkerSessionProjection(
                UUID.randomUUID(), worker.id(), UUID.randomUUID(), asnId,
                WorkerReceivingSessionStatus.COMPLETED, ReceivingMode.ASN_MATCHING, null, null
        );
        when(workerSessionQueryRepository.findSessionByWorkerId(worker.id())).thenReturn(Optional.of(completed));

        UUID workerId = worker.id();

        assertThatThrownBy(() -> queryService.getCurrentSession(workerId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_SESSION_INVALID_STATE);
    }

    @Test
    void getWorkerStatistics_validDate_returnsAggregatedCounts() {
        when(workerSessionQueryRepository.countCompletedReceiptsByWorkerId(eq(worker.id()), any(Instant.class), any(Instant.class)))
                .thenReturn(4L);
        when(receivedUnitQueryRepository.countUnitsScannedByWorkerId(eq(worker.id()), any(Instant.class), any(Instant.class)))
                .thenReturn(18L);

        WorkerStatisticsProjection stats = queryService.getWorkerStatistics(worker.id(), LocalDate.of(2026, 12, 4));

        assertThat(stats.receiptsReceived()).isEqualTo(4L);
        assertThat(stats.unitsScanned()).isEqualTo(18L);
    }

    @Test
    void findRootUnitsByWorkerSessionId_nestedUnitsAndContents_buildsTree() {
        UUID sessionId = UUID.randomUUID();
        UUID rootId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();

        when(workerSessionQueryRepository.findStatusById(sessionId))
                .thenReturn(Optional.of(WorkerReceivingSessionStatus.COMPLETED));
        when(receivedUnitQueryRepository.findAllUnitsByWorkerSessionId(sessionId)).thenReturn(List.of(
                new ReceivedUnitNodeProjection(rootId, "PALLET-1", null),
                new ReceivedUnitNodeProjection(childId, "BOX-1", rootId)
        ));
        when(receivedContentQueryRepository.findAllContentsByWorkerSessionId(sessionId)).thenReturn(List.of(
                new ReceivedContentNodeProjection(childId, "BOX-1", SKU, 10L)
        ));

        List<ReceivedUnitStructureDto> result = queryService.findRootUnitsByWorkerSessionId(sessionId);

        assertThat(result).hasSize(1);
        ReceivedUnitStructureDto root = result.getFirst();
        assertThat(root.lpn()).isEqualTo("PALLET-1");
        assertThat(root.contents()).isEmpty();
        assertThat(root.childUnits()).hasSize(1);
        assertThat(root.childUnits().getFirst().lpn()).isEqualTo("BOX-1");
        assertThat(root.childUnits().getFirst().contents())
                .containsExactly(new ReceivedContentStructureDto("BOX-1", SKU, 10L));
    }

    @Test
    void findRootUnitsByWorkerSessionId_missingOrOpenSession_throwsIllegalStateException() {
        UUID missingId = UUID.randomUUID();
        UUID openId = UUID.randomUUID();
        when(workerSessionQueryRepository.findStatusById(missingId)).thenReturn(Optional.empty());
        when(workerSessionQueryRepository.findStatusById(openId))
                .thenReturn(Optional.of(WorkerReceivingSessionStatus.IN_PROCESS));

        assertThatThrownBy(() -> queryService.findRootUnitsByWorkerSessionId(missingId))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> queryService.findRootUnitsByWorkerSessionId(openId))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void findActualSkuQuantitiesByReceiptId_missingOrOpenReceipt_throwsIllegalStateException() {
        UUID missingId = UUID.randomUUID();
        UUID openId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findStatusById(missingId)).thenReturn(Optional.empty());
        when(goodsReceiptQueryRepository.findStatusById(openId))
                .thenReturn(Optional.of(GoodsReceiptStatus.OPEN));

        assertThatThrownBy(() -> queryService.findActualSkuQuantitiesByReceiptId(missingId))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> queryService.findActualSkuQuantitiesByReceiptId(openId))
                .isInstanceOf(IllegalStateException.class);
    }
}
