package com.waregang.receivingservice.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.ContentRepositoryJpa;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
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
class QueryAndPaginationIT extends BaseIT {

    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;
    @Autowired private GoodsReceiptQueryService goodsReceiptQueryService;
    @Autowired private ContentRepositoryJpa contentRepositoryJpa;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @Test
    void asnSearch_substringIlikeEscapedAndDeterministicPagination_returnsSubstringMatchesAndNoDuplicates() throws Exception {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        Instant sameExpectedArrival = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

        asnCommandService.createAsn(asnRequest("1", "Acme_Alpha", sameExpectedArrival).toCommand(), WAREHOUSE_ID);
        asnCommandService.createAsn(asnRequest("2", "acme_Beta", sameExpectedArrival).toCommand(), WAREHOUSE_ID);
        asnCommandService.createAsn(asnRequest("3", "AcmeXGamma", sameExpectedArrival).toCommand(), WAREHOUSE_ID);
        asnCommandService.createAsn(asnRequest("4", "Super Acme_Delta", sameExpectedArrival).toCommand(), WAREHOUSE_ID);

        // Substring "acme_" must match Acme_Alpha, acme_Beta, and Super Acme_Delta, NOT AcmeXGamma (escaped _)
        var filtered = mockMvcTester.get()
                .uri("/api/receiving-service/asns/v2/search?vendor=acme_")
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        filtered.extractingPath("$.totalElements").isEqualTo(3);

        // Multi-page pagination with identical arrivalTimeline.expected must return all 4 unique IDs across 2 pages
        List<String> collectedIds = new ArrayList<>();
        for (int page = 0; page < 2; page++) {
            MvcTestResult result = mockMvcTester.get()
                    .uri("/api/receiving-service/asns/v2/search?page=" + page + "&size=2")
                    .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                    .exchange();
            assertThat(result).hasStatus(HttpStatus.OK);
            JsonNode content = jsonMapper.readTree(result.getResponse().getContentAsString()).get("content");
            for (JsonNode item : content) {
                collectedIds.add(item.get("id").asString());
            }
        }
        assertThat(collectedIds).hasSize(4);
        assertThat(new HashSet<>(collectedIds)).hasSize(4);
    }

    @Test
    void handlingUnitsV3_substringParentLpnAndTieBreakerPagination_returnsDeterministicPages() throws Exception {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String p1 = "PAL_A-" + suffix;
        String p2 = "X-PAL_A-" + suffix;
        String c1 = "BOX-1-" + suffix;
        String c2 = "BOX-2-" + suffix;
        String c3 = "BOX-3-" + suffix;

        UUID asnId = asnCommandService.createAsn(new CreateAsnRequest(
                "EXT-" + suffix,
                "ASN-" + suffix,
                WAREHOUSE_ID,
                "Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", p1, null),
                        new CreateUnitRequest("PALLET", p2, null),
                        new CreateUnitRequest("BOX", c1, p1),
                        new CreateUnitRequest("BOX", c2, p1),
                        new CreateUnitRequest("BOX", c3, p2)
                ),
                List.of(new CreateContentRequest(c1, "SKU-1", 5L))
        ).toCommand(), WAREHOUSE_ID);

        // Case-insensitive substring "pal_a" matches children of both PAL_A-... and X-PAL_A-...
        var filtered = mockMvcTester.get()
                .uri("/api/receiving-service/asns/v3/{asnId}/handling-units?parent_lpn=pal_a", asnId)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        filtered.extractingPath("$.content.length()").isEqualTo(3);
        filtered.extractingPath("$.hasNext").isEqualTo(false);

        // Sort on non-unique field "type" across 5 units (size=2 -> 3 cursor pages) yields 5 distinct IDs
        Set<String> unitIds = new HashSet<>();
        String cursor = null;
        int pages = 0;
        do {
            String uri = "/api/receiving-service/asns/v3/{asnId}/handling-units?sort=type,asc&size=2"
                    + (cursor != null ? "&cursor=" + cursor : "");
            MvcTestResult result = mockMvcTester.get()
                    .uri(uri, asnId)
                    .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                    .exchange();
            assertThat(result).hasStatus(HttpStatus.OK);
            JsonNode tree = jsonMapper.readTree(result.getResponse().getContentAsString());
            for (JsonNode item : tree.get("content")) {
                unitIds.add(item.get("id").asString());
            }
            boolean hasNext = tree.get("hasNext").asBoolean();
            cursor = hasNext ? tree.get("nextCursor").asString() : null;
            pages++;
        } while (cursor != null);

        assertThat(pages).isEqualTo(3);
        assertThat(unitIds).hasSize(5);
    }

    @Test
    void goodsReceiptsAndReceivedUnits_criteriaSearchSubstringIlikeAndTotalsOptimization_workAgainstPostgres() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String parent1 = "PAL_1-" + suffix;
        String parent2 = "OTHER_PAL_1-" + suffix;
        String child1 = "BOX_1-" + suffix;
        String child2 = "BOX_2-" + suffix;
        String sku1 = "SKU-1-" + suffix;
        String sku2 = "SKU-2-" + suffix;

        UUID asnId = asnCommandService.createAsn(new CreateAsnRequest(
                "EXT-" + suffix,
                "ASN-" + suffix,
                WAREHOUSE_ID,
                "Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", parent1, null),
                        new CreateUnitRequest("PALLET", parent2, null),
                        new CreateUnitRequest("BOX", child1, parent1),
                        new CreateUnitRequest("BOX", child2, parent2)
                ),
                List.of(
                        new CreateContentRequest(child1, sku1, 10L),
                        new CreateContentRequest(child1, sku2, 5L)
                )
        ).toCommand(), WAREHOUSE_ID);

        // EXISTS query check
        assertThat(contentRepositoryJpa.existsBySkuAndAsn_Id(sku1, asnId)).isTrue();
        assertThat(contentRepositoryJpa.existsBySkuAndAsn_Id("MISSING-SKU", asnId)).isFalse();

        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand("ASN-" + suffix, "GATE-1", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();

        // Zero units/contents yet: combined received totals returns (0, 0)
        assertThat(goodsReceiptQueryService.findReceivedTotalsByAsnId(asnId).receivedHandlingUnits()).isZero();
        assertThat(goodsReceiptQueryService.findReceivedTotalsByAsnId(asnId).receivedQty()).isZero();

        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(parent1, worker));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(child1, worker));
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku1, 4L, worker));
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku2, 6L, worker));
        receivingProcessCommandService.getBackToPreviousUnit(worker);
        receivingProcessCommandService.getBackToPreviousUnit(worker);
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(parent2, worker));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(child2, worker));

        // 4 units scanned, 1 unit has 2 contents (4 + 6 = 10) -> single query returns exact (4, 10)
        var summaryBody = mockMvcTester.get()
                .uri("/api/receiving-service/asns/v3/{asnId}/summary", asnId)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        summaryBody.extractingPath("$.totalHandlingUnits").isEqualTo(4);
        summaryBody.extractingPath("$.totalQty").isEqualTo(15);
        summaryBody.extractingPath("$.receivedHandlingUnits").isEqualTo(4);
        summaryBody.extractingPath("$.receivedQty").isEqualTo(10);

        // Criteria projection GET /goods-receipts/v2 (default sort id DESC)
        mockMvcTester.get()
                .uri("/api/receiving-service/goods-receipts/v2?status=OPEN")
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.content[0].id").isEqualTo(receiptId.toString());

        // Unfiltered received units (cursor page) -> 4 units
        var allUnits = mockMvcTester.get()
                .uri("/api/receiving-service/goods-receipts/v3/{receiptId}/received-units", receiptId)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        allUnits.extractingPath("$.content.length()").isEqualTo(4);
        allUnits.extractingPath("$.hasNext").isEqualTo(false);

        // Substring ILIKE parent_lpn="pal_1" matches child1 (PAL_1-...) and child2 (OTHER_PAL_1-...)
        var filteredUnits = mockMvcTester.get()
                .uri("/api/receiving-service/goods-receipts/v3/{receiptId}/received-units?parent_lpn=pal_1", receiptId)
                .with(SecurityMockMvcRequestPostProcessors.authentication(auth(manager)))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        filteredUnits.extractingPath("$.content.length()").isEqualTo(2);
        filteredUnits.extractingPath("$.hasNext").isEqualTo(false);
        filteredUnits.extractingPath("$.content[*].lpn").asArray().containsExactlyInAnyOrder(child1, child2);
    }

    private static UsernamePasswordAuthenticationToken auth(UserPrincipal principal) {
        return new UsernamePasswordAuthenticationToken(principal, null, principal.authorities());
    }

    private static CreateAsnRequest asnRequest(String suffix, String vendorName, Instant expectedArrival) {
        String lpn = "PALLET-" + suffix + "-" + UUID.randomUUID().toString().substring(0, 4);
        return new CreateAsnRequest(
                "EXT-" + suffix + "-" + UUID.randomUUID().toString().substring(0, 4),
                "ASN-" + suffix + "-" + UUID.randomUUID().toString().substring(0, 4),
                WAREHOUSE_ID,
                vendorName,
                expectedArrival,
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, "SKU-" + suffix, 10L))
        );
    }
}
