package com.waregang.receiving_service.receivingprocess.domain.model;

import com.waregang.receiving_service.receivingprocess.internal.domain.ReceivedUnitJpa;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReceivedUnitTest {

    private static final String LPN = "LPN-001";

    @Test
    void equalsAndHashCode_sameAndDifferentIds_behaveCorrectly() {
        UUID id = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();
        ReceivedUnitJpa first = ReceivedUnitJpa.reconstitute(id, LPN, null, sessionId, receiptId);
        ReceivedUnitJpa second = ReceivedUnitJpa.reconstitute(id, "OTHER", null, sessionId, receiptId);
        ReceivedUnitJpa different = ReceivedUnitJpa.reconstitute(UUID.randomUUID(), LPN, null, sessionId, receiptId);

        assertThat(first)
                .isEqualTo(first)
                .isEqualTo(second)
                .hasSameHashCodeAs(second)
                .isNotEqualTo(different)
                .isNotEqualTo("not-a-unit");
        assertThat(first.isNew()).isFalse();
    }
}
