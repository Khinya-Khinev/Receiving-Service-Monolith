package com.waregang.receiving_service.advancedshippingnotice.domain;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HandlingUnitJpaTest {

    private static final String EXTERNAL_ID = "EXT-1";
    private static final String ASN_NUMBER = "ASN-1";
    private static final String WAREHOUSE_ID = "WH-1";
    private static final String VENDOR = "Vendor";
    private static final String PARENT_LPN = "LPN-1";
    private static final String CHILD_LPN = "LPN-2";
    private static final String SKU = "SKU-100";
    private static final Long QUANTITY = 20L;

    @Test
    void fillWithContent_validContent_addsContentToHandlingUnit() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpa.create(EXTERNAL_ID, ASN_NUMBER, WAREHOUSE_ID, VENDOR, Instant.now());
        HandlingUnitJpa unit = HandlingUnitJpa.create(PARENT_LPN, PARENT_LPN, null, asn);

        unit.fillWithContent(SKU, QUANTITY);

        assertThat(unit.getContents()).hasSize(1);
        var content = unit.getContents().iterator().next();
        assertThat(content.getSku()).isEqualTo(SKU);
        assertThat(content.getQuantity()).isEqualTo(QUANTITY);
        assertThat(content.getContainerUnit()).isSameAs(unit);
    }

    @Test
    void reconstitute_withAndWithoutParent_createsReferenceProxiesAndMarksNotNew() {
        UUID unitId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID asnId = UUID.randomUUID();

        HandlingUnitJpa child = HandlingUnitJpa.reconstitute(
                unitId, CHILD_LPN, PARENT_LPN + "/" + CHILD_LPN, parentId, HandlingUnitType.BOX, asnId
        );
        HandlingUnitJpa root = HandlingUnitJpa.reconstitute(
                UUID.randomUUID(), PARENT_LPN, PARENT_LPN, null, HandlingUnitType.PALLET, asnId
        );

        assertThat(child.isNew()).isFalse();
        assertThat(child.getAsn().getId()).isEqualTo(asnId);
        assertThat(child.getParentUnit()).isNotNull();
        assertThat(child.getParentUnit().getId()).isEqualTo(parentId);
        assertThat(root.getParentUnit()).isNull();
        assertThat(root.isNew()).isFalse();
    }

    @Test
    void equals_sameIdAndDifferentId_followsEntityIdentity() {
        UUID id = UUID.randomUUID();
        UUID asnId = UUID.randomUUID();
        HandlingUnitJpa first = HandlingUnitJpa.reconstitute(
                id, PARENT_LPN, PARENT_LPN, null, HandlingUnitType.DEFAULT, asnId
        );
        HandlingUnitJpa sameId = HandlingUnitJpa.reconstitute(
                id, CHILD_LPN, CHILD_LPN, null, HandlingUnitType.BOX, asnId
        );
        HandlingUnitJpa otherId = HandlingUnitJpa.reconstitute(
                UUID.randomUUID(), PARENT_LPN, PARENT_LPN, null, HandlingUnitType.DEFAULT, asnId
        );

        assertThat(first)
                .isEqualTo(sameId)
                .hasSameHashCodeAs(sameId)
                .isNotEqualTo(otherId)
                .isNotEqualTo("not-a-unit");
    }
}
