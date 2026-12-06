package com.waregang.receiving_service.receivingprocess.domain.model;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receivingprocess.event.ClosedGoodsReceiptEvent;
import com.waregang.receiving_service.receivingprocess.event.OpenedGoodsReceiptEvent;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.test_utils.mothers.GoodsReceiptMother;
import com.waregang.receiving_service.test_utils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GoodsReceiptTest {

    private static final String WAREHOUSE_A = "WH-001";
    private static final String WAREHOUSE_B = "WH-002";
    private static final String ASN_NUMBER = "ASN-999";
    private static final String GATE_NUMBER = "GATE-01";

    @Test
    void open_validParams_createsOpenReceiptAndRegistersOpenedEvent() {
        UUID managerId = UUID.randomUUID();
        UUID deliveryId = UUID.randomUUID();

        GoodsReceiptJpa receipt = GoodsReceiptJpa.open(
                managerId, deliveryId, WAREHOUSE_A,
                ReceivingMode.ASN_MATCHING, ASN_NUMBER, GATE_NUMBER
        );

        assertThat(receipt.getStatus()).isEqualTo(GoodsReceiptStatus.OPEN);
        assertThat(receipt.getWarehouseId()).isEqualTo(WAREHOUSE_A);
        assertThat(receipt.getGateNumber()).isEqualTo(GATE_NUMBER);
        assertThat(receipt.getAsnId()).isEqualTo(deliveryId);

        assertThat(receipt.pullDomainEvents())
                .hasSize(1)
                .first()
                .isInstanceOf(OpenedGoodsReceiptEvent.class);
    }

    @Test
    void ensureAvailableForJoin_workerWarehouseMismatch_throwsAppException() {
        UUID deliveryId = UUID.randomUUID();
        GoodsReceiptJpa receipt = GoodsReceiptMother.openReceipt(deliveryId, UUID.randomUUID());
        UserPrincipal foreignWorker = UserPrincipalMother.worker(WAREHOUSE_B);

        assertThatThrownBy(() -> receipt.ensureAvailableForJoin(foreignWorker))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WAREHOUSE_MISMATCH);
    }

    @Test
    void close_openReceipt_setsStatusToClosedAndRegistersClosedEvent() {
        GoodsReceiptJpa receipt = GoodsReceiptMother.openReceipt(UUID.randomUUID(), UUID.randomUUID());

        receipt.close();

        assertThat(receipt.getStatus()).isEqualTo(GoodsReceiptStatus.CLOSED);
        assertThat(receipt.pullDomainEvents())
                .hasSize(1)
                .first()
                .isInstanceOf(ClosedGoodsReceiptEvent.class);
    }

    @Test
    void close_alreadyClosedReceipt_throwsAppException() {
        GoodsReceiptJpa receipt = GoodsReceiptMother.closedReceipt(UUID.randomUUID());

        assertThatThrownBy(receipt::close)
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_INVALID_STATE);
    }

    @Test
    void equalsAndHashCode_sameAndDifferentIds_behaveCorrectly() {
        GoodsReceiptJpa first = GoodsReceiptMother.openReceipt(UUID.randomUUID(), UUID.randomUUID());
        GoodsReceiptJpa sameId = GoodsReceiptJpa.reconstitute(
                first.getId(), first.getStatus(), first.getGateNumber(),
                first.getManagerId(), first.getAsnId(), first.getWarehouseId(), first.getReceivingMode()
        );
        GoodsReceiptJpa different = GoodsReceiptMother.openReceipt(UUID.randomUUID(), UUID.randomUUID());

        assertThat(first)
                .isEqualTo(first)
                .isEqualTo(sameId)
                .hasSameHashCodeAs(sameId)
                .isNotEqualTo(different)
                .isNotEqualTo("not-a-receipt");
        GoodsReceiptJpa opened = GoodsReceiptJpa.open(
                first.getManagerId(), first.getAsnId(), first.getWarehouseId(),
                first.getReceivingMode(), "ASN-1", first.getGateNumber()
        );
        assertThat(opened.isNew()).isTrue();
        assertThat(sameId.isNew()).isFalse();
    }
}
