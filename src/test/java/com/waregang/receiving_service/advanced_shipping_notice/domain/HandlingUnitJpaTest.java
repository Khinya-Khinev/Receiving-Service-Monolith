package com.waregang.receiving_service.advanced_shipping_notice.domain;

import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.HandlingUnitJpa;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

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
    void create_withoutParentUnit_createsUnitWithRootPath() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpa.create(EXTERNAL_ID, ASN_NUMBER, WAREHOUSE_ID, VENDOR, LocalDateTime.now());

        HandlingUnitJpa unit = HandlingUnitJpa.create(PARENT_LPN, PARENT_LPN, null, asn);

        assertThat(unit.getLpn()).isEqualTo(PARENT_LPN);
        assertThat(unit.getPath()).isEqualTo(PARENT_LPN);
        assertThat(unit.getParentUnit()).isNull();
        assertThat(unit.getAsn()).isSameAs(asn);
    }

    @Test
    void create_withParentUnit_createsChildUnitWithExtendedPath() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpa.create(EXTERNAL_ID, ASN_NUMBER, WAREHOUSE_ID, VENDOR, LocalDateTime.now());
        HandlingUnitJpa parent = HandlingUnitJpa.create(PARENT_LPN, PARENT_LPN, null, asn);

        HandlingUnitJpa child = HandlingUnitJpa.create(CHILD_LPN, PARENT_LPN + "/" + CHILD_LPN, parent, asn);

        assertThat(child.getLpn()).isEqualTo(CHILD_LPN);
        assertThat(child.getPath()).isEqualTo(PARENT_LPN + "/" + CHILD_LPN);
        assertThat(child.getParentUnit()).isEqualTo(parent);
        assertThat(child.getAsn()).isSameAs(asn);
    }

    @Test
    void fillWithContent_validContent_addsContentToHandlingUnit() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpa.create(EXTERNAL_ID, ASN_NUMBER, WAREHOUSE_ID, VENDOR, LocalDateTime.now());
        HandlingUnitJpa unit = HandlingUnitJpa.create(PARENT_LPN, PARENT_LPN, null, asn);

        unit.fillWithContent(SKU, QUANTITY);

        assertThat(unit.getContents()).hasSize(1);
        var content = unit.getContents().iterator().next();
        assertThat(content.getSku()).isEqualTo(SKU);
        assertThat(content.getQuantity()).isEqualTo(QUANTITY);
        assertThat(content.getContainerUnit()).isSameAs(unit);
    }
}
