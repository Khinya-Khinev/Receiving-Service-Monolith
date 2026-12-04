package com.waregang.receiving_service.receivingprocess.domain.model;

import com.waregang.receiving_service.receivingprocess.internal.domain.ReceivedContentJpa;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReceivedContentTest {

    private static final String SKU = "SKU-123";
    private static final Long QUANTITY = 10L;

    @Test
    void equalsAndHashCode_sameAndDifferentIds_behaveCorrectly() {
        UUID id = UUID.randomUUID();
        ReceivedContentJpa first = ReceivedContentJpa.reconstitute(id, SKU, QUANTITY, null);
        ReceivedContentJpa second = ReceivedContentJpa.reconstitute(id, "OTHER", 1L, null);
        ReceivedContentJpa different = ReceivedContentJpa.reconstitute(UUID.randomUUID(), SKU, QUANTITY, null);

        assertThat(first)
                .isEqualTo(first)
                .isEqualTo(second)
                .hasSameHashCodeAs(second)
                .isNotEqualTo(different)
                .isNotEqualTo("not-a-content");
    }
}
