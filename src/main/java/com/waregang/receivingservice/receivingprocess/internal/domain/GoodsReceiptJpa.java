package com.waregang.receivingservice.receivingprocess.internal.domain;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.IdGenerator;
import com.waregang.receivingservice.common.errorcode.ReceivingErrorCode;
import com.waregang.receivingservice.common.AggregateRoot;
import com.waregang.receivingservice.common.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.event.ClosedGoodsReceiptEvent;
import com.waregang.receivingservice.receivingprocess.event.OpenedGoodsReceiptEvent;
import com.waregang.receivingservice.security.UserPrincipal;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.domain.Persistable;

import java.util.Objects;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "goods_receipts")
public class GoodsReceiptJpa extends AggregateRoot implements Persistable<UUID> {

    @Id
    @Column(name = "id", updatable = false, unique = true, nullable = false, columnDefinition = "uuid")
    private UUID id;

    @Column(name = "receiving_status", nullable = false)
    @Enumerated(value = EnumType.STRING)
    private GoodsReceiptStatus status;

    @Column(name = "gate_number")
    private String gateNumber;

    @Column(name = "manager_id", nullable = false)
    private UUID managerId;

    @Column(name = "asn_id", nullable = false)
    private UUID asnId;

    @Column(name = "warehouse_id")
    private String warehouseId;

    @Column(name = "receiving_mode", nullable = false)
    @Enumerated(value = EnumType.STRING)
    private ReceivingMode receivingMode;

    private GoodsReceiptJpa(
            UUID managerId,
            UUID asnId,
            String warehouseId,
            String gateNumber,
            ReceivingMode receivingMode
    ) {
        this.id = IdGenerator.generate();
        this.status = GoodsReceiptStatus.OPEN;
        this.managerId = managerId;
        this.asnId = asnId;
        this.warehouseId = warehouseId;
        this.gateNumber = gateNumber;
        this.receivingMode = receivingMode;
    }

    public static GoodsReceiptJpa open(
            UUID managerId,
            UUID asnId,
            String warehouseId,
            ReceivingMode receivingMode, // Passed for the event
            String asnNumber,           // Passed for the event
            String gateNumber
    ) {
        GoodsReceiptJpa receipt = new GoodsReceiptJpa(managerId, asnId, warehouseId, gateNumber, receivingMode);
        receipt.registerOpenedEvent(asnNumber, receivingMode);
        return receipt;
    }

    public static GoodsReceiptJpa reconstitute(
            UUID id,
            GoodsReceiptStatus status,
            String gateNumber,
            UUID managerId,
            UUID asnId,
            String warehouseId,
            ReceivingMode receivingMode
    ) {
        GoodsReceiptJpa receipt = new GoodsReceiptJpa();
        receipt.id = id;
        receipt.status = status;
        receipt.gateNumber = gateNumber;
        receipt.managerId = managerId;
        receipt.asnId = asnId;
        receipt.warehouseId = warehouseId;
        receipt.receivingMode = receivingMode;
        receipt.isNew = false;
        return receipt;
    }

    private void registerOpenedEvent(String asnNumber, ReceivingMode receivingMode) {
        registerEvent(new OpenedGoodsReceiptEvent(
                this.id,
                asnNumber,
                this.gateNumber,
                this.warehouseId,
                receivingMode
        ));
    }

    public void ensureAvailableForJoin(UserPrincipal worker) {
        if (this.status != GoodsReceiptStatus.OPEN)
            throw AppException.of(ReceivingErrorCode.RECEIPT_INVALID_STATE)
                    .with("actual_status", this.status)
                    .with("expected_status", GoodsReceiptStatus.OPEN);

        ensureOwnedByWarehouse(worker.warehouseId());
    }

    public void ensureOwnedByWarehouse(String warehouseId) {
        if (!Objects.equals(warehouseId, this.warehouseId)) {
            throw AppException.of(ReceivingErrorCode.WAREHOUSE_MISMATCH)
                    .with("actual_wh", warehouseId)
                    .with("expected_wh", this.warehouseId);
        }
    }

    public void close() {
        if (this.status == GoodsReceiptStatus.CLOSED) {
            throw AppException.of(ReceivingErrorCode.RECEIPT_INVALID_STATE)
                    .with("expected_status", GoodsReceiptStatus.OPEN)
                    .with("current_status", GoodsReceiptStatus.CLOSED);
        }

        this.status = GoodsReceiptStatus.CLOSED;

        registerClosedEvent();
    }

    private void registerClosedEvent() {
        registerEvent(new ClosedGoodsReceiptEvent(
                this.id,
                this.asnId,
                this.gateNumber
        ));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(this.id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof GoodsReceiptJpa other)) return false;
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
