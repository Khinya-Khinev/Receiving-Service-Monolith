package com.waregang.receiving_service.receiving_process.internal.domain.model;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.IdGenerator;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.common.internal.model.AggregateRoot;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receiving_process.WorkerSessionClosedEvent;
import com.waregang.receiving_service.security.UserPrincipal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PACKAGE)


public class WorkerReceivingSession extends AggregateRoot {

    private static final String LPN_PATH_SEPARATOR = "/";
    private UUID id;
    private UUID workerId;
    private UUID receiptId;
    private UUID inboundDeliveryId;
    private WorkerReceivingSessionStatus status;
    private ReceivingMode receivingMode;
    private String currentUnitLpnPath;
    private UUID currentUnitId;
    private LocalDateTime startedAt;
    private @Nullable LocalDateTime completedAt;

    private WorkerReceivingSession(
            UserPrincipal user,
            UUID receiptId,
            ReceivingMode receivingMode,
            UUID inboundDeliveryId
    ) {
        this.id = IdGenerator.generate();
        this.workerId = user.id();
        this.receiptId = receiptId;
        this.status = WorkerReceivingSessionStatus.IN_PROCESS;
        this.receivingMode = receivingMode;
        this.inboundDeliveryId = inboundDeliveryId;
        this.startedAt = LocalDateTime.now();
    }

    public static WorkerReceivingSession createWithBundledWorker(
            UserPrincipal user,
            UUID receiptId,
            ReceivingMode receivingMode,
            UUID inboundDeliveryId
    ) {
        return new WorkerReceivingSession(user, receiptId, receivingMode, inboundDeliveryId);
    }
    
    public static WorkerReceivingSession reconstitute(
            UUID id,
            UUID workerId,
            UUID receiptId,
            UUID asnId,
            WorkerReceivingSessionStatus status,
            ReceivingMode receivingMode,
            String currentUnitLpnPath,
            UUID currentUnitId,
            LocalDateTime startedAt,
            @Nullable LocalDateTime completedAt
    ) {
        var session = new WorkerReceivingSession();
        session.id = id;
        session.workerId = workerId;
        session.receiptId = receiptId;
        session.inboundDeliveryId = asnId;
        session.status = status;
        session.receivingMode = receivingMode;
        session.currentUnitLpnPath = currentUnitLpnPath;
        session.currentUnitId = currentUnitId;
        session.startedAt = startedAt;
        session.completedAt = completedAt;
        return session;
    }

    @Nullable
    public String getCurrentUnitLpn() {
        if (currentUnitLpnPath == null) {
            return null;
        }
        int lastSlash = currentUnitLpnPath.lastIndexOf(LPN_PATH_SEPARATOR);
        return currentUnitLpnPath.substring(lastSlash + 1);
    }


    public void ensureAvailableForHandlingUnitScan() {
        if (status != WorkerReceivingSessionStatus.IN_PROCESS)
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with("expected_status", "in_process");
    }


    public void ensureAvailableForContentScan() {
        if (status != WorkerReceivingSessionStatus.IN_PROCESS)
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with("expected_status", WorkerReceivingSessionStatus.IN_PROCESS)
                    .with("worker_session_id", this.id);

        if (currentUnitLpnPath == null || currentUnitId == null)
            throw AppException.of(ReceivingErrorCode.EMPTY_LPN_NOT_ALLOWED)
                    .with("receiving_mode", this.receivingMode)
                    .with("worker_session_id", this.id);
    }

    public void navigateToUnit(UUID newCurrentUnitId, String lpnSegment) {
        this.currentUnitLpnPath = (this.currentUnitLpnPath == null)
                ? LPN_PATH_SEPARATOR + lpnSegment
                : this.currentUnitLpnPath + LPN_PATH_SEPARATOR + lpnSegment;
        this.currentUnitId = newCurrentUnitId;
    }

    public void navigateBack(@Nullable UUID parentUnitId) {
        if (this.currentUnitId == null) {
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with("reason", "сannot go back, no unit has been scanned yet.");
        }

        int lastSlash = this.currentUnitLpnPath.lastIndexOf('/');
        this.currentUnitLpnPath = lastSlash > 0 ? this.currentUnitLpnPath.substring(0, lastSlash) : null;
        this.currentUnitId = parentUnitId;
    }

    public void complete() {
        this.status = WorkerReceivingSessionStatus.COMPLETED;
        this.currentUnitLpnPath = null;
        this.currentUnitId = null;
        this.completedAt = LocalDateTime.now();

        registerEvent(new WorkerSessionClosedEvent(this.id));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorkerReceivingSession other)) return false;
        return Objects.equals(this.id, other.id);
    }
}