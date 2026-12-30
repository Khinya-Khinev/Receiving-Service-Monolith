package com.waregang.receivingservice.receivingprocess.internal.domain;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.IdGenerator;
import com.waregang.receivingservice.common.model.AggregateRoot;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.event.WorkerSessionClosedEvent;
import com.waregang.receivingservice.security.UserPrincipal;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PACKAGE)
@Entity
@Table(name = "worker_receiving_sessions", uniqueConstraints = {
        @UniqueConstraint(
                name = "uk_worker_active_session",
                columnNames = {"worker_id", "worker_receiving_session_status"}
        )
})
public class WorkerReceivingSessionJpa extends AggregateRoot implements Persistable<UUID> {

    private static final String LPN_PATH_SEPARATOR = "/";

    @Id
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "worker_id", nullable = false, updatable = false)
    private UUID workerId;

    @Column(name = "receipt_id", nullable = false, updatable = false)
    private UUID receiptId;

    @Column(name = "asn_id", nullable = false, updatable = false)
    private UUID asnId;

    @Enumerated(EnumType.STRING)
    @Column(name = "worker_receiving_session_status", nullable = false)
    private WorkerReceivingSessionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "receiving_mode", nullable = false, updatable = false)
    private ReceivingMode receivingMode;

    @Nullable
    @Column(name = "current_unit_lpn_path", columnDefinition = "text")
    private String currentUnitLpnPath;

    @Nullable
    @Column(name = "current_unit_id")
    private UUID currentUnitId;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private @Nullable Instant completedAt;

    private WorkerReceivingSessionJpa(
            UserPrincipal user,
            UUID receiptId,
            ReceivingMode receivingMode,
            UUID asnId
    ) {
        this.id = IdGenerator.generate();
        this.workerId = user.id();
        this.receiptId = receiptId;
        this.status = WorkerReceivingSessionStatus.IN_PROCESS;
        this.receivingMode = receivingMode;
        this.asnId = asnId;
        this.startedAt = Instant.now();
    }

    public static WorkerReceivingSessionJpa createWithBundledWorker(
            UserPrincipal user,
            UUID receiptId,
            ReceivingMode receivingMode,
            UUID asnId
    ) {
        return new WorkerReceivingSessionJpa(user, receiptId, receivingMode, asnId);
    }

    @SuppressWarnings("java:S107")
    public static WorkerReceivingSessionJpa reconstitute(
            UUID id,
            UUID workerId,
            UUID receiptId,
            UUID asnId,
            WorkerReceivingSessionStatus status,
            ReceivingMode receivingMode,
            @Nullable String currentUnitLpnPath,
            @Nullable UUID currentUnitId,
            Instant startedAt,
            @Nullable Instant completedAt
    ) {
        var session = new WorkerReceivingSessionJpa();
        session.id = id;
        session.workerId = workerId;
        session.receiptId = receiptId;
        session.asnId = asnId;
        session.status = status;
        session.receivingMode = receivingMode;
        session.currentUnitLpnPath = currentUnitLpnPath;
        session.currentUnitId = currentUnitId;
        session.startedAt = startedAt;
        session.completedAt = completedAt;
        session.isNew = false;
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
        if (lpnSegment == null || lpnSegment.isBlank() || lpnSegment.indexOf(LPN_PATH_SEPARATOR) >= 0) {
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with("reason", "LPN must not be blank or contain '/'.");
        }
        this.currentUnitLpnPath = (this.currentUnitLpnPath == null)
                ? LPN_PATH_SEPARATOR + lpnSegment
                : this.currentUnitLpnPath + LPN_PATH_SEPARATOR + lpnSegment;
        this.currentUnitId = newCurrentUnitId;
    }

    public void navigateBack(@Nullable UUID parentUnitId) {
        if (this.currentUnitId == null) {
            throw AppException.of(ReceivingErrorCode.WORKER_SESSION_INVALID_STATE)
                    .with("reason", "cannot go back, no unit has been scanned yet.");
        }

        int lastSlash = this.currentUnitLpnPath.lastIndexOf('/');
        this.currentUnitLpnPath = lastSlash > 0 ? this.currentUnitLpnPath.substring(0, lastSlash) : null;
        this.currentUnitId = parentUnitId;
    }

    public void complete() {
        this.status = WorkerReceivingSessionStatus.COMPLETED;
        this.currentUnitLpnPath = null;
        this.currentUnitId = null;
        this.completedAt = Instant.now();

        registerEvent(new WorkerSessionClosedEvent(this.id, this.completedAt));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WorkerReceivingSessionJpa other)) return false;
        return Objects.equals(this.id, other.id);
    }

    @Transient
    private boolean isNew = true;

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.isNew = false;
    }
}
