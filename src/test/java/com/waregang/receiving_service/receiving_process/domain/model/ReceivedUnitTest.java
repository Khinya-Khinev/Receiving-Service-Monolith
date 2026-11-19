package com.waregang.receiving_service.receiving_process.domain.model;

import com.waregang.receiving_service.receiving_process.internal.domain.model.ReceivedUnit;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReceivedUnitTest {

    private static final String LPN = "LPN-001";

    @Test
    void create_validParams_createsReceivedUnit() {
        UUID parentUnitId = UUID.randomUUID();
        UUID workerSessionId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();

        ReceivedUnit unit = ReceivedUnit.create(LPN, parentUnitId, workerSessionId, receiptId);

        assertThat(unit.getId()).isNotNull();
        assertThat(unit.getLpn()).isEqualTo(LPN);
        assertThat(unit.getParentUnitId()).isEqualTo(parentUnitId);
        assertThat(unit.getWorkerSessionId()).isEqualTo(workerSessionId);
        assertThat(unit.getReceiptId()).isEqualTo(receiptId);
    }
}
