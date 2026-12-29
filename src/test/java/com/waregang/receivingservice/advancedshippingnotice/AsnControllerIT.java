package com.waregang.receivingservice.advancedshippingnotice;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.testutils.security.HttpTestUtils;
import com.waregang.receivingservice.testutils.security.WithMockUserPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@AutoConfigureMockMvc
class AsnControllerIT extends BaseIT {

    private static final String BASE_V2 = "/api/receiving-service/asns/v2";
    private static final String BASE_V3 = "/api/receiving-service/asns/v3";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @Test
    @WithMockUserPrincipal(authorities = {Authority.MANAGER})
    void createAndGetAsn_v2_validAndDuplicate_returns201Then200And409OnDuplicate() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        CreateAsnRequest request = validRequest(suffix);
        String payload = jsonMapper.writeValueAsString(request);

        MvcTestResult created = mockMvcTester.post()
                .uri(BASE_V2)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .exchange();

        assertThat(created).hasStatus(HttpStatus.CREATED);
        String asnId = jsonMapper.readTree(created.getResponse().getContentAsString()).get("asnId").asString();

        var fetched = mockMvcTester.get()
                .uri(BASE_V2 + "/{asnId}", asnId)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        fetched.extractingPath("$.id").isEqualTo(asnId);
        fetched.extractingPath("$.asnNumber").isEqualTo(request.asnNumber());

        mockMvcTester.post()
                .uri(BASE_V2)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.number-already-exists");

        // Duplicate external_id with unique asn_number & lpn -> 409 asn.external-id-already-exists
        CreateAsnRequest dupExternalId = new CreateAsnRequest(
                request.externalId(),
                "ASN-UNIQ-" + suffix,
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", "PAL-UNIQ-1-" + suffix, null)),
                List.of(new CreateContentRequest("PAL-UNIQ-1-" + suffix, "SKU-U1-" + suffix, 5L))
        );
        mockMvcTester.post()
                .uri(BASE_V2)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dupExternalId))
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.external-id-already-exists");

        // Duplicate LPN with unique external_id & asn_number -> 409 asn.lpn-already-exists
        String existingLpn = request.unitRequests().getFirst().lpn();
        CreateAsnRequest dupLpn = new CreateAsnRequest(
                "EXT-UNIQ-2-" + suffix,
                "ASN-UNIQ-2-" + suffix,
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", existingLpn, null)),
                List.of(new CreateContentRequest(existingLpn, "SKU-U2-" + suffix, 5L))
        );
        mockMvcTester.post()
                .uri(BASE_V2)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dupLpn))
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.lpn-already-exists");
    }

    @Test
    @WithMockUserPrincipal(authorities = {Authority.MANAGER})
    void getAsn_missingId_returns404() {
        mockMvcTester.get()
                .uri(BASE_V2 + "/{asnId}", UUID.randomUUID())
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.not-found");
    }

    @Test
    @WithMockUserPrincipal(authorities = {Authority.MANAGER})
    void searchAsns_invalidSortOrDateRange_returns400() {
        mockMvcTester.get()
                .uri(BASE_V2 + "/search?sort=unknownField,asc")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("validation.invalid_sort_field");

        Instant from = Instant.now().minus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        Instant to = Instant.now().minus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        mockMvcTester.get()
                .uri(BASE_V2 + "/search?from_date=" + from + "&to_date=" + to)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("validation.invalid_date_range");
    }

    @Test
    @WithMockUserPrincipal(authorities = {Authority.WORKER})
    void asnEndpoints_workerRole_returns403() {
        mockMvcTester.post()
                .uri(BASE_V2)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validRequest("403")))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        mockMvcTester.get()
                .uri(BASE_V2 + "/search")
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void asnEndpoints_otherWarehouseManager_hidesSearchAndDeniesDirectAccess() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UserPrincipal wh1Manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal wh999Manager = UserPrincipalMother.manager("WH-999");

        // Creating ASN for WH-999 as WH-001 manager -> 403 WAREHOUSE_MISMATCH
        mockMvcTester.post()
                .uri(BASE_V2)
                .with(HttpTestUtils.asUser(wh1Manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validRequest("OTHER-" + suffix, "WH-999")))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.warehouse-mismatch");

        // Create WH-001 ASN and fetch unit ID as WH-001 manager
        MvcTestResult created = mockMvcTester.post()
                .uri(BASE_V2)
                .with(HttpTestUtils.asUser(wh1Manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validRequest(suffix, WAREHOUSE_ID)))
                .exchange();
        assertThat(created).hasStatus(HttpStatus.CREATED);
        String asnId = jsonMapper.readTree(created.getResponse().getContentAsString()).get("asnId").asString();

        MvcTestResult unitsResult = mockMvcTester.get()
                .uri(BASE_V3 + "/{asnId}/handling-units", asnId)
                .with(HttpTestUtils.asUser(wh1Manager))
                .exchange();
        assertThat(unitsResult).hasStatus(HttpStatus.OK);
        String unitId = jsonMapper.readTree(unitsResult.getResponse().getContentAsString())
                .get("content").get(0).get("id").asString();

        // WH-999 manager search excludes WH-001 ASNs
        mockMvcTester.get()
                .uri(BASE_V2 + "/search?vendor=Acme")
                .with(HttpTestUtils.asUser(wh999Manager))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.totalElements").isEqualTo(0);

        // WH-999 manager gets 403 WAREHOUSE_MISMATCH on all direct ASN detail/unit/content endpoints
        mockMvcTester.get()
                .uri(BASE_V2 + "/{asnId}", asnId)
                .with(HttpTestUtils.asUser(wh999Manager))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.warehouse-mismatch");

        mockMvcTester.get()
                .uri(BASE_V3 + "/{asnId}/summary", asnId)
                .with(HttpTestUtils.asUser(wh999Manager))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.warehouse-mismatch");

        mockMvcTester.get()
                .uri(BASE_V2 + "/{asnId}/handling-units", asnId)
                .with(HttpTestUtils.asUser(wh999Manager))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.warehouse-mismatch");

        mockMvcTester.get()
                .uri(BASE_V3 + "/{asnId}/handling-units", asnId)
                .with(HttpTestUtils.asUser(wh999Manager))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.warehouse-mismatch");

        mockMvcTester.get()
                .uri(BASE_V3 + "/{asnId}/handling-units/{unitId}/contents", asnId, unitId)
                .with(HttpTestUtils.asUser(wh999Manager))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.warehouse-mismatch");
    }

    private static CreateAsnRequest validRequest(String suffix) {
        return validRequest(suffix, WAREHOUSE_ID);
    }

    private static CreateAsnRequest validRequest(String suffix, String warehouseId) {
        String lpn = "PALLET-" + suffix;
        return new CreateAsnRequest(
                "EXT-" + suffix,
                "ASN-" + suffix,
                warehouseId,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, "SKU-" + suffix, 10L))
        );
    }
}
