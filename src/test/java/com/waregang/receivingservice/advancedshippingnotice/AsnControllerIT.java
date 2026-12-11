package com.waregang.receivingservice.advancedshippingnotice;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.testutils.BaseIT;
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
                .hasStatus(HttpStatus.CONFLICT);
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

    private static CreateAsnRequest validRequest(String suffix) {
        String lpn = "PALLET-" + suffix;
        return new CreateAsnRequest(
                "EXT-" + suffix,
                "ASN-" + suffix,
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, "SKU-" + suffix, 10L))
        );
    }
}
