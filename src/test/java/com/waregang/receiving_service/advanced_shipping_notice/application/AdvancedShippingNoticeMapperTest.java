package com.waregang.receiving_service.advanced_shipping_notice.application;

import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.AsnResponse;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.CreateAsnRequest;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.CreateContentRequest;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.CreateUnitRequest;
import com.waregang.receiving_service.advanced_shipping_notice.internal.application.AdvancedShippingNoticeMapper;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.HandlingUnitJpa;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AdvancedShippingNoticeMapperTest {

    private static final String EXTERNAL_ID = "EXT-001";
    private static final String ASN_NUMBER = "ASN-001";
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String VENDOR_NAME = "Acme Supplies";
    private static final String PARENT_LPN = "PALLET-01";
    private static final String CHILD_LPN = "BOX-01";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 25L;
    private static final LocalDateTime EXPECTED_DATE = LocalDateTime.of(2030, 5, 20, 10, 0);

    private final AdvancedShippingNoticeMapper mapper = new AdvancedShippingNoticeMapper();

    @Test
    void toEntity_validRequestWithHierarchicalUnits_createsEntityWithUnitsAndContents() {
        CreateAsnRequest request = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                EXPECTED_DATE,
                List.of(
                        new CreateUnitRequest("PALLET", PARENT_LPN, null),
                        new CreateUnitRequest("BOX", CHILD_LPN, PARENT_LPN)
                ),
                List.of(
                        new CreateContentRequest(CHILD_LPN, SKU, QUANTITY)
                )
        );

        AdvancedShippingNoticeJpa result = mapper.toEntity(request);

        assertThat(result.getExternalId()).isEqualTo(EXTERNAL_ID);
        assertThat(result.getAsnNumber()).isEqualTo(ASN_NUMBER);
        assertThat(result.getWarehouseId()).isEqualTo(WAREHOUSE_ID);
        assertThat(result.getVendorName()).isEqualTo(VENDOR_NAME);
        assertThat(result.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.EXPECTED);
        assertThat(result.getArrivalTimeline().getExpected()).isEqualTo(EXPECTED_DATE);
        assertThat(result.getHandlingUnits()).hasSize(2);

        HandlingUnitJpa childUnit = result.getHandlingUnits().stream()
                .filter(u -> u.getLpn().equals(CHILD_LPN))
                .findFirst()
                .orElseThrow();
        assertThat(childUnit.getParentUnit()).isNotNull();
        assertThat(childUnit.getParentUnit().getLpn()).isEqualTo(PARENT_LPN);
        assertThat(childUnit.getPath()).isEqualTo(PARENT_LPN + "/" + CHILD_LPN);
        assertThat(childUnit.getContents()).hasSize(1);

        var content = childUnit.getContents().iterator().next();
        assertThat(content.getSku()).isEqualTo(SKU);
        assertThat(content.getQuantity()).isEqualTo(QUANTITY);
    }

    @Test
    void toAsnResponse_validEntity_returnsAsnResponse() {
        UUID asnId = UUID.randomUUID();
        LocalDateTime actualDate = LocalDateTime.of(2030, 5, 20, 9, 30);
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpa.reconstitute(
                asnId,
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                ReceivingMode.ASN_MATCHING,
                AdvancedShippingNoticeStatus.ARRIVED,
                0,
                VENDOR_NAME,
                EXPECTED_DATE,
                actualDate
        );

        AsnResponse response = mapper.toAsnResponse(asn);

        assertThat(response.id()).isEqualTo(asnId);
        assertThat(response.asnNumber()).isEqualTo(ASN_NUMBER);
        assertThat(response.vendorName()).isEqualTo(VENDOR_NAME);
        assertThat(response.status()).isEqualTo(AdvancedShippingNoticeStatus.ARRIVED);
        assertThat(response.expectedArrivalDate()).isEqualTo(EXPECTED_DATE);
        assertThat(response.actualArrivalDate()).isEqualTo(actualDate);
    }
}
