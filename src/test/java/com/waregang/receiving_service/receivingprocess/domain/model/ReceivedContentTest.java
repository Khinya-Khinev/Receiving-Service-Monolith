package com.waregang.receiving_service.receivingprocess.domain.model;

import com.waregang.receiving_service.receivingprocess.internal.domain.model.ReceivedContent;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReceivedContentTest {

    private static final String SKU = "SKU-123";
    private static final Long QUANTITY = 10L;

    @Test
    void create_validParams_createsReceivedContent() {
        UUID containerUnitId = UUID.randomUUID();

        ReceivedContent content = ReceivedContent.create(SKU, QUANTITY, containerUnitId);

        assertThat(content.getId()).isNotNull();
        assertThat(content.getSku()).isEqualTo(SKU);
        assertThat(content.getQuantity()).isEqualTo(QUANTITY);
        assertThat(content.getContainerUnitId()).isEqualTo(containerUnitId);
    }
}
