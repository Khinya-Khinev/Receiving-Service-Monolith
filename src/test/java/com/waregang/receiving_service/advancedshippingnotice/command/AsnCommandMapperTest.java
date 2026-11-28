package com.waregang.receiving_service.advancedshippingnotice.command;

import com.waregang.receiving_service.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.dto.CreateContentCommand;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.dto.CreateUnitCommand;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.mapper.AsnCommandMapper;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AsnCommandMapperTest {

    private static final String EXTERNAL_ID = "EXT-001";
    private static final String ASN_NUMBER = "ASN-001";
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String VENDOR_NAME = "Acme Supplies";
    private static final String PARENT_LPN = "PALLET-01";
    private static final String CHILD_LPN = "BOX-01";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 25L;
    private static final Instant EXPECTED_DATE = Instant.parse("2030-05-20T10:00:00Z");

    private final AsnCommandMapper mapper = new AsnCommandMapper();

    @Test
    void toEntity_validCommandWithHierarchicalUnits_createsEntityWithUnitsAndContents() {
        CreateAsnCommand command = new CreateAsnCommand(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                EXPECTED_DATE,
                List.of(
                        new CreateUnitCommand("BOX", CHILD_LPN, PARENT_LPN),
                        new CreateUnitCommand("PALLET", PARENT_LPN, null)
                ),
                List.of(
                        new CreateContentCommand(CHILD_LPN, SKU, QUANTITY)
                )
        );

        AdvancedShippingNoticeJpa result = mapper.toEntity(command);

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
    void toEntity_deepOutOfOrderHierarchy_buildsThreeLevelPathAndLeavesIntermediateEmpty() {
        CreateAsnCommand command = new CreateAsnCommand(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                EXPECTED_DATE,
                List.of(
                        new CreateUnitCommand("BOX", "TRAY-01", CHILD_LPN),
                        new CreateUnitCommand("BOX", CHILD_LPN, PARENT_LPN),
                        new CreateUnitCommand("PALLET", PARENT_LPN, null)
                ),
                List.of(new CreateContentCommand("TRAY-01", SKU, QUANTITY))
        );

        AdvancedShippingNoticeJpa result = mapper.toEntity(command);

        HandlingUnitJpa tray = result.getHandlingUnits().stream()
                .filter(u -> u.getLpn().equals("TRAY-01"))
                .findFirst()
                .orElseThrow();
        HandlingUnitJpa middleBox = result.getHandlingUnits().stream()
                .filter(u -> u.getLpn().equals(CHILD_LPN))
                .findFirst()
                .orElseThrow();
        assertThat(tray.getPath()).isEqualTo(PARENT_LPN + "/" + CHILD_LPN + "/TRAY-01");
        assertThat(middleBox.getContents()).isEmpty();
    }

    @Test
    void toEntity_cyclicOrMissingParentHierarchy_throwsIllegalArgumentException() {
        CreateAsnCommand cyclicCommand = new CreateAsnCommand(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                EXPECTED_DATE,
                List.of(
                        new CreateUnitCommand("BOX", "A", "B"),
                        new CreateUnitCommand("BOX", "B", "A")
                ),
                List.of()
        );

        assertThatThrownBy(() -> mapper.toEntity(cyclicCommand))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cyclic or missing parent LPN");
    }
}
