package com.waregang.receiving_service.receivingprocess.domain.model;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.receivingprocess.event.WorkerSessionClosedEvent;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receiving_service.test_utils.mothers.WorkerSessionMother;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkerReceivingSessionTest {

    private static final String PALLET_LPN = "PALLET-001";
    private static final String BOX_LPN = "BOX-100";

    @Test
    void navigateToUnit_deepNesting_buildsCorrectLpnPath() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        UUID palletId = UUID.randomUUID();
        UUID boxId = UUID.randomUUID();

        session.navigateToUnit(palletId, PALLET_LPN);
        session.navigateToUnit(boxId, BOX_LPN);

        assertThat(session.getCurrentUnitId()).isEqualTo(boxId);
        assertThat(session.getCurrentUnitLpnPath()).isEqualTo("/" + PALLET_LPN + "/" + BOX_LPN);
        assertThat(session.getCurrentUnitLpn()).isEqualTo(BOX_LPN);
    }

    @Test
    void navigateBack_withParentUnit_returnsToParentUnit() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        UUID palletId = UUID.randomUUID();
        UUID boxId = UUID.randomUUID();

        session.navigateToUnit(palletId, PALLET_LPN);
        session.navigateToUnit(boxId, BOX_LPN);

        session.navigateBack(palletId);

        assertThat(session.getCurrentUnitId()).isEqualTo(palletId);
        assertThat(session.getCurrentUnitLpnPath()).isEqualTo("/" + PALLET_LPN);
        assertThat(session.getCurrentUnitLpn()).isEqualTo(PALLET_LPN);
    }

    @Test
    void navigateBack_noUnitScanned_throwsAppException() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );

        assertThatThrownBy(() -> session.navigateBack(null))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_SESSION_INVALID_STATE);
    }

    @Test
    void ensureAvailableForContentScan_noActiveUnit_throwsAppException() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );

        assertThatThrownBy(session::ensureAvailableForContentScan)
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.EMPTY_LPN_NOT_ALLOWED);
    }

    @Test
    void ensureAvailableForContentScan_activeUnit_succeeds() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        session.navigateToUnit(UUID.randomUUID(), PALLET_LPN);

        session.ensureAvailableForContentScan();

        assertThat(session.getCurrentUnitLpn()).isEqualTo(PALLET_LPN);
    }

    @Test
    void complete_activeSession_resetsUnitAndRegistersClosedEvent() {
        WorkerReceivingSessionJpa session = WorkerSessionMother.sessionFocusedOnUnit(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "/" + PALLET_LPN
        );

        session.complete();

        assertThat(session.getStatus()).isEqualTo(WorkerReceivingSessionStatus.COMPLETED);
        assertThat(session.getCurrentUnitId()).isNull();
        assertThat(session.getCurrentUnitLpnPath()).isNull();

        assertThat(session.pullDomainEvents())
                .hasSize(1)
                .first()
                .isInstanceOf(WorkerSessionClosedEvent.class)
                .extracting("workerSessionId")
                .isEqualTo(session.getId());
    }

    @Test
    void getCurrentUnitLpn_nullAndNestedPath_returnsExpectedSegment() {
        WorkerReceivingSessionJpa empty = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        WorkerReceivingSessionJpa nested = WorkerSessionMother.sessionFocusedOnUnit(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "/" + PALLET_LPN + "/" + BOX_LPN
        );

        assertThat(empty.getCurrentUnitLpn()).isNull();
        assertThat(nested.getCurrentUnitLpn()).isEqualTo(BOX_LPN);
    }

    @Test
    void ensureAvailableForHandlingUnitScan_completedSession_throwsAppException() {
        WorkerReceivingSessionJpa completed = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        completed.complete();

        assertThatThrownBy(completed::ensureAvailableForHandlingUnitScan)
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WORKER_SESSION_INVALID_STATE);
    }

    @Test
    void equalsAndHashCode_sameAndDifferentIds_behaveCorrectly() {
        WorkerReceivingSessionJpa first = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        WorkerReceivingSessionJpa sameId = WorkerReceivingSessionJpa.reconstitute(
                first.getId(), first.getWorkerId(), first.getReceiptId(), first.getAsnId(),
                first.getStatus(), first.getReceivingMode(), null, null, first.getStartedAt(), null
        );
        WorkerReceivingSessionJpa different = WorkerSessionMother.newWorkerSession(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );

        assertThat(first)
                .isEqualTo(first)
                .isEqualTo(sameId)
                .hasSameHashCodeAs(sameId)
                .isNotEqualTo(different)
                .isNotEqualTo("not-a-session");
        assertThat(sameId.isNew()).isFalse();
    }
}
