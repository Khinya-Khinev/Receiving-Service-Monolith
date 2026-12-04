package com.waregang.receiving_service.test_utils.builders;

import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;

import java.util.UUID;

public class GoodsReceiptBuilder {
    private UUID id = UUID.randomUUID();
    private GoodsReceiptStatus status = GoodsReceiptStatus.OPEN;
    private String gateNumber = "GATE-01";
    private UUID managerId = UUID.randomUUID();
    private UUID asnId = UUID.randomUUID();
    private String warehouseId = "WH-001";

    public static GoodsReceiptBuilder aGoodsReceipt() {
        return new GoodsReceiptBuilder();
    }

    public GoodsReceiptBuilder withId(UUID id) {
        this.id = id;
        return this;
    }

    public GoodsReceiptBuilder withStatus(GoodsReceiptStatus status) {
        this.status = status;
        return this;
    }

    public GoodsReceiptBuilder withGateNumber(String gateNumber) {
        this.gateNumber = gateNumber;
        return this;
    }

    public GoodsReceiptBuilder withManagerId(UUID managerId) {
        this.managerId = managerId;
        return this;
    }

    public GoodsReceiptBuilder withAsnId(UUID asnId) {
        this.asnId = asnId;
        return this;
    }

    public GoodsReceiptBuilder withWarehouseId(String warehouseId) {
        this.warehouseId = warehouseId;
        return this;
    }

    public GoodsReceiptJpa build() {
        return GoodsReceiptJpa.reconstitute(
                id, status, gateNumber, managerId, asnId, warehouseId, ReceivingMode.ASN_MATCHING
        );
    }

    public GoodsReceiptJpa buildOpened() {
        return GoodsReceiptJpa.open(
                managerId,
                asnId,
                warehouseId,
                ReceivingMode.ASN_MATCHING,
                "ASN",
                gateNumber
        );
    }
}