package com.waregang.receivingservice.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.testutils.security.HttpTestUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@AutoConfigureMockMvc
class CursorPaginationIT extends BaseIT {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String OTHER_WAREHOUSE_ID = "WH-999";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @Test
    void asnSearchV3_duplicateSortKeysAndMidPaginationInsert_returnsUniqueItemsAndRejectsTampering() throws Exception {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal otherManager = UserPrincipalMother.manager(OTHER_WAREHOUSE_ID);
        Instant sharedExpected = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

        Set<UUID> initialIds = new HashSet<>();
        for (int i = 1; i <= 5; i++) {
            initialIds.add(asnCommandService.createAsn(asnRequest("INIT-" + i, "Acme-" + i, sharedExpected).buildCommand(WAREHOUSE_ID), WAREHOUSE_ID));
        }
        asnCommandService.createAsn(asnRequest("OTHER", "Acme-Other", sharedExpected).buildCommand(OTHER_WAREHOUSE_ID), OTHER_WAREHOUSE_ID);

        MvcTestResult page1Result = mockMvcTester.get()
                .uri("/api/receiving-service/asns/v3/search?size=2")
                .with(HttpTestUtils.asUser(manager))
                .exchange();
        assertThat(page1Result).hasStatus(HttpStatus.OK);
        JsonNode page1 = jsonMapper.readTree(page1Result.getResponse().getContentAsString());
        assertThat(page1.get("hasNext").asBoolean()).isTrue();
        assertThat(page1.get("size").asInt()).isEqualTo(2);

        List<UUID> seen = new ArrayList<>();
        collectIds(page1, seen);
        String cursor1 = page1.get("nextCursor").asString();

        // Insert both a newer row that sorts ahead of page 1 and an older row sorting after page 1 mid-pagination
        UUID midInsertAheadId = asnCommandService.createAsn(
                asnRequest("MID-AHEAD", "Acme-Ahead", sharedExpected.plus(1, ChronoUnit.DAYS)).buildCommand(WAREHOUSE_ID),
                WAREHOUSE_ID
        );
        UUID midInsertBehindId = asnCommandService.createAsn(
                asnRequest("MID-EARLIER", "Acme-Mid", sharedExpected.minus(1, ChronoUnit.DAYS)).buildCommand(WAREHOUSE_ID),
                WAREHOUSE_ID
        );

        // Changing filter or sort while reusing cursor1 must fail with 400 INVALID_CURSOR
        mockMvcTester.get()
                .uri("/api/receiving-service/asns/v3/search?size=2&vendor=Acme&cursor=" + cursor1)
                .with(HttpTestUtils.asUser(manager))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("validation.invalid_cursor");

        mockMvcTester.get()
                .uri("/api/receiving-service/asns/v3/search?size=2&sort=vendorName,asc&cursor=" + cursor1)
                .with(HttpTestUtils.asUser(manager))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("validation.invalid_cursor");

        // Reusing manager's cursor from another warehouse must fail hash check (400 INVALID_CURSOR)
        mockMvcTester.get()
                .uri("/api/receiving-service/asns/v3/search?size=2&cursor=" + cursor1)
                .with(HttpTestUtils.asUser(otherManager))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("validation.invalid_cursor");

        String cursor = cursor1;
        while (cursor != null) {
            MvcTestResult nextResult = mockMvcTester.get()
                    .uri("/api/receiving-service/asns/v3/search?size=2&cursor=" + cursor)
                    .with(HttpTestUtils.asUser(manager))
                    .exchange();
            assertThat(nextResult).hasStatus(HttpStatus.OK);
            JsonNode page = jsonMapper.readTree(nextResult.getResponse().getContentAsString());
            collectIds(page, seen);
            cursor = page.get("hasNext").asBoolean() ? page.get("nextCursor").asString() : null;
        }

        // Original 5 WH-001 ASNs plus mid-inserted row behind cursor appear cleanly; ahead row never shifts page 2 or duplicates page 1
        assertThat(seen)
                .hasSize(6)
                .doesNotContain(midInsertAheadId);
        assertThat(new HashSet<>(seen)).containsExactlyInAnyOrderElementsOf(union(initialIds, midInsertBehindId));
    }

    @Test
    void goodsReceiptsAndUnitsV3_multiPageTraversalWithTiesAndOpenApi_returnsConsistentPages() throws Exception {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        Instant arrival = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

        List<UUID> receiptIds = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            String asnNumber = "ASN-GR-" + i + "-" + UUID.randomUUID().toString().substring(0, 4);
            asnCommandService.createAsn(asnRequest("GR-" + i, "Vendor", arrival).withAsnNumber(asnNumber).buildCommand(WAREHOUSE_ID), WAREHOUSE_ID);
            UUID receiptId = goodsReceiptCommandService.startReceiving(
                    new StartReceivingCommand(asnNumber, "SHARED-GATE", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
            ).receiptId();
            receiptIds.add(receiptId);
        }

        // Traverse goods-receipts/v3 sorted by duplicate gateNumber ("SHARED-GATE")
        List<UUID> traversedReceipts = traverseAllIds("/api/receiving-service/goods-receipts/v3?size=2&sort=gateNumber,asc", manager);
        assertThat(traversedReceipts).hasSize(5);
        assertThat(new HashSet<>(traversedReceipts)).containsExactlyInAnyOrderElementsOf(receiptIds);

        // Scan 5 handling units into first receipt and traverse received-units/v3 in 3 cursor pages
        UUID targetReceiptId = receiptIds.getFirst();
        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, targetReceiptId));
        for (int i = 1; i <= 5; i++) {
            receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand("LPN-" + i + "-" + UUID.randomUUID().toString().substring(0, 4), worker));
        }

        List<UUID> traversedUnits = traverseAllIds(
                "/api/receiving-service/goods-receipts/v3/" + targetReceiptId + "/received-units?size=2&sort=lpn,asc",
                worker
        );
        assertThat(traversedUnits).hasSize(5);
        assertThat(new HashSet<>(traversedUnits)).hasSize(5);

        // OpenAPI docs should render cleanly with new v3 routes
        mockMvcTester.get()
                .uri("/v3/api-docs")
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    private List<UUID> traverseAllIds(String baseUri, UserPrincipal principal) throws Exception {
        List<UUID> ids = new ArrayList<>();
        String cursor = null;
        do {
            String uri = cursor == null ? baseUri : baseUri + "&cursor=" + cursor;
            MvcTestResult result = mockMvcTester.get()
                    .uri(uri)
                    .with(HttpTestUtils.asUser(principal))
                    .exchange();
            assertThat(result).hasStatus(HttpStatus.OK);
            JsonNode page = jsonMapper.readTree(result.getResponse().getContentAsString());
            collectIds(page, ids);
            cursor = page.get("hasNext").asBoolean() ? page.get("nextCursor").asString() : null;
        } while (cursor != null);
        return ids;
    }

    private static void collectIds(JsonNode page, List<UUID> target) {
        for (JsonNode item : page.get("content")) {
            target.add(UUID.fromString(item.get("id").asString()));
        }
    }

    private static Set<UUID> union(Set<UUID> base, UUID extra) {
        Set<UUID> merged = new HashSet<>(base);
        merged.add(extra);
        return merged;
    }

    private static AsnRequestBuilder asnRequest(String suffix, String vendorName, Instant expectedArrival) {
        return new AsnRequestBuilder(suffix, vendorName, expectedArrival);
    }

    private static final class AsnRequestBuilder {
        private final String suffix;
        private final String vendorName;
        private final Instant expectedArrival;
        private String asnNumber;

        private AsnRequestBuilder(String suffix, String vendorName, Instant expectedArrival) {
            this.suffix = suffix + "-" + UUID.randomUUID().toString().substring(0, 4);
            this.vendorName = vendorName;
            this.expectedArrival = expectedArrival;
            this.asnNumber = "ASN-" + this.suffix;
        }

        private AsnRequestBuilder withAsnNumber(String asnNumber) {
            this.asnNumber = asnNumber;
            return this;
        }

        private CreateAsnCommand buildCommand(String warehouseId) {
            String lpn = "PALLET-" + suffix;
            return new CreateAsnRequest(
                    "EXT-" + suffix,
                    asnNumber,
                    warehouseId,
                    vendorName,
                    expectedArrival,
                    List.of(new CreateUnitRequest("PALLET", lpn, null)),
                    List.of(new CreateContentRequest(lpn, "SKU-" + suffix, 10L))
            ).toCommand();
        }
    }
}
