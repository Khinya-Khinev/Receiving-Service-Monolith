package com.waregang.receivingservice.advancedshippingnotice;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.AdvancedShippingNoticeRepositoryJpa;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.testutils.security.WithMockUserPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@AutoConfigureMockMvc
@WithMockUserPrincipal(authorities = {Authority.MANAGER})
class AsnQueryIT extends BaseIT {

    private static final String BASE_URL = "/api/receiving-service/asns";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private AdvancedShippingNoticeRepositoryJpa asnRepositoryJpa;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;
    @MockitoBean private SecurityContextRepository securityContextRepository;

    @Test
    void getAsnSummary_v3_beforeAndDuringReceiving_returnsExpectedAndReceivedTotals() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String asnNumber = "ASN-" + suffix;
        String rootLpn = "PALLET-" + suffix;
        String childLpn = "BOX-" + suffix;
        String sku1 = "SKU-1-" + suffix;
        String sku2 = "SKU-2-" + suffix;

        UUID asnId = asnCommandService.createAsn(new CreateAsnRequest(
                "EXT-" + suffix,
                asnNumber,
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", rootLpn, null),
                        new CreateUnitRequest("BOX", childLpn, rootLpn)
                ),
                List.of(
                        new CreateContentRequest(rootLpn, sku1, 10L),
                        new CreateContentRequest(childLpn, sku2, 5L)
                )
        ).toCommand(), WAREHOUSE_ID);

        var beforeBody = mockMvcTester.get()
                .uri(BASE_URL + "/v3/{asn_id}/summary", asnId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        beforeBody.extractingPath("$.id").isEqualTo(asnId.toString());
        beforeBody.extractingPath("$.totalHandlingUnits").isEqualTo(2);
        beforeBody.extractingPath("$.receivedHandlingUnits").isEqualTo(0);
        beforeBody.extractingPath("$.totalQty").isEqualTo(15);
        beforeBody.extractingPath("$.receivedQty").isEqualTo(0);

        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand(asnNumber, "GATE-01", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();
        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(rootLpn, worker));
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku1, 7L, worker));

        var duringBody = mockMvcTester.get()
                .uri(BASE_URL + "/v3/{asn_id}/summary", asnId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        duringBody.extractingPath("$.totalHandlingUnits").isEqualTo(2);
        duringBody.extractingPath("$.receivedHandlingUnits").isEqualTo(1);
        duringBody.extractingPath("$.totalQty").isEqualTo(15);
        duringBody.extractingPath("$.receivedQty").isEqualTo(7);
    }

    @Test
    void handlingUnitsV2AndV3AndContentsV3_existingAsn_returnsSplitAndFilteredData() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String rootLpn = "PALLET-" + suffix;
        String childLpn = "BOX-" + suffix;
        String sku1 = "SKU-A-" + suffix;
        String sku2 = "SKU-B-" + suffix;

        UUID asnId = asnCommandService.createAsn(new CreateAsnRequest(
                "EXT-" + suffix,
                "ASN-" + suffix,
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", rootLpn, null),
                        new CreateUnitRequest("BOX", childLpn, rootLpn)
                ),
                List.of(
                        new CreateContentRequest(rootLpn, sku1, 4L),
                        new CreateContentRequest(childLpn, sku2, 9L)
                )
        ).toCommand(), WAREHOUSE_ID);

        UUID boxUnitId = asnRepositoryJpa.findByIdWithHandlingUnits(asnId).orElseThrow()
                .getHandlingUnits().stream()
                .filter(hu -> hu.getLpn().equals(childLpn))
                .map(HandlingUnitJpa::getId)
                .findFirst()
                .orElseThrow();

        // v2 returns combined AsnDetailsResponse
        var v2Body = mockMvcTester.get()
                .uri(BASE_URL + "/v2/{asn_id}/handling-units", asnId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        v2Body.extractingPath("$.units.length()").isEqualTo(2);
        v2Body.extractingPath("$.contents.length()").isEqualTo(2);

        // v3 without parent_lpn filter keeps root units via LEFT JOIN
        var v3AllUnitsBody = mockMvcTester.get()
                .uri(BASE_URL + "/v3/{asn_id}/handling-units?sort=lpn,asc", asnId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        v3AllUnitsBody.extractingPath("$.content.length()").isEqualTo(2);
        v3AllUnitsBody.extractingPath("$.hasNext").isEqualTo(false);
        v3AllUnitsBody.extractingPath("$.nextCursor").isEqualTo(null);

        // v3 with filters returns matching child unit
        var v3UnitsBody = mockMvcTester.get()
                .uri(BASE_URL + "/v3/{asn_id}/handling-units?type=BOX&parent_lpn=" + rootLpn + "&sort=lpn,asc", asnId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        v3UnitsBody.extractingPath("$.content.length()").isEqualTo(1);
        v3UnitsBody.extractingPath("$.hasNext").isEqualTo(false);
        v3UnitsBody.extractingPath("$.content[0].id").isEqualTo(boxUnitId.toString());
        v3UnitsBody.extractingPath("$.content[0].type").isEqualTo("BOX");
        v3UnitsBody.extractingPath("$.content[0].lpn").isEqualTo(childLpn);
        v3UnitsBody.extractingPath("$.content[0].parentLpn").isEqualTo(rootLpn);

        // v3 unit contents returns simple SkuQuantityDto list
        var contentsBody = mockMvcTester.get()
                .uri(BASE_URL + "/v3/{asn_id}/handling-units/{unit_id}/contents", asnId, boxUnitId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        contentsBody.extractingPath("$.length()").isEqualTo(1);
        contentsBody.extractingPath("$[0].sku").isEqualTo(sku2);
        contentsBody.extractingPath("$[0].quantity").isEqualTo(9);

        // Missing unit in ASN returns 404
        mockMvcTester.get()
                .uri(BASE_URL + "/v3/{asn_id}/handling-units/{unit_id}/contents", asnId, UUID.randomUUID())
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void trgmSubstringSearch_matchesMiddleOfVendorNameAndParentLpn_andGinIndexesExist() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String rootLpn = "PALLET-MID-" + suffix;
        String childLpn = "BOX-" + suffix;

        UUID asnId = asnCommandService.createAsn(new CreateAsnRequest(
                "EXT-" + suffix,
                "ASN-" + suffix,
                WAREHOUSE_ID,
                "Global Acme Logistics",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", rootLpn, null),
                        new CreateUnitRequest("BOX", childLpn, rootLpn)
                ),
                List.of(new CreateContentRequest(childLpn, "SKU-" + suffix, 3L))
        ).toCommand(), WAREHOUSE_ID);

        mockMvcTester.get()
                .uri(BASE_URL + "/v3/search?vendor=acme")
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.content[?(@.id=='" + asnId + "')]").isNotEmpty();

        mockMvcTester.get()
                .uri(BASE_URL + "/v3/{asn_id}/handling-units?parent_lpn=llet-mid", asnId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.content[0].lpn").isEqualTo(childLpn);

        List<String> trgmIndexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE indexname LIKE '%_trgm' ORDER BY indexname",
                String.class
        );
        org.assertj.core.api.Assertions.assertThat(trgmIndexes).containsExactly(
                "idx_asn_lower_vendor_name_trgm",
                "idx_handling_units_lower_lpn_trgm",
                "idx_rhu_lower_lpn_trgm"
        );
    }
}
