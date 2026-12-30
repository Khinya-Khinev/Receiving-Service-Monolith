package com.waregang.receivingservice.audit;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.testutils.security.HttpTestUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/**
 * Integration regression tests isolated from C-1/C-2 (via MockMvcTester + {@code asUser}/{@code csrf}):
 * - C-3: global X-Idempotency-Key leaks Manager's cached 201 to Worker (bypasses @PreAuthorize)
 *        (body-hash verification was intentionally removed in favor of principal/method/URI scoping)
 * - M-17: v3 cursor pagination returns 500 on nullable gate_number / expected_arrival_date
 * - M-24: cross-warehouse ASN read returns 409 instead of 403/404
 */
@AutoConfigureMockMvc
class AuditIdempotencyIsolationIT extends BaseIT {

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    // C-3: Worker reusing Manager's X-Idempotency-Key must get 403, not Manager's cached 201.
    @Test
    void createAsn_sameIdempotencyKeyAcrossUsers_deniesWorkerWith403() {
        UserPrincipal manager = UserPrincipalMother.manager("WH-001");
        UserPrincipal worker = UserPrincipalMother.worker("WH-001");
        String sharedKey = "c3-shared-" + UUID.randomUUID();
        String payload = validAsnPayload("WH-001");

        MvcTestResult mgrRes = mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, sharedKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .exchange();
        assertThat(mgrRes).hasStatus(HttpStatus.CREATED);

        MvcTestResult wrkRes = mockMvcTester.post()
                .uri("/api/receiving-service/asns/v2")
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, sharedKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload)
                .exchange();

        assertThat(wrkRes.getResponse().getStatus())
                .as("C-3: WORKER reusing MANAGER's X-Idempotency-Key must not bypass @PreAuthorize and receive 201")
                .isEqualTo(HttpStatus.FORBIDDEN.value());
    }

    // M-17: v3 cursor pagination on GoodsReceipt sorted by nullable gateNumber crashes with 500 when gate_number IS NULL.
    @Test
    void getGoodsReceiptsCursor_nullGateNumber_returns200() {
        jdbcTemplate.update(
                "INSERT INTO goods_receipts (id, asn_id, manager_id, warehouse_id, receiving_status, receiving_mode, gate_number) " +
                        "VALUES (?, ?, ?, ?, 'OPEN', 'ASN_MATCHING', NULL)",
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "WH-001"
        );
        // Second row ensures hasNext=true so CursorCodec.encode is invoked on the NULL gate_number row
        jdbcTemplate.update(
                "INSERT INTO goods_receipts (id, asn_id, manager_id, warehouse_id, receiving_status, receiving_mode, gate_number) " +
                        "VALUES (?, ?, ?, ?, 'OPEN', 'ASN_MATCHING', 'G-99')",
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "WH-001"
        );

        MvcTestResult res = mockMvcTester.get()
                .uri("/api/receiving-service/goods-receipts/v3?sort=gateNumber,desc&size=1")
                .with(HttpTestUtils.asUser(UserPrincipalMother.manager("WH-001")))
                .exchange();

        assertThat(res.getResponse().getStatus())
                .as("M-17: cursor pagination sorted by nullable gateNumber must return 200, not 500")
                .isEqualTo(HttpStatus.OK.value());
    }

    // M-17: v3 cursor pagination on ASN (default sort expected_arrival_date DESC) crashes with 500 when NULL.
    @Test
    void searchAsnsCursor_nullExpectedArrivalDate_returns200() {
        jdbcTemplate.update(
                "INSERT INTO asn (id, external_id, asn_number, warehouse_id, vendor_name, expected_arrival_date, status, receiving_mode, version) " +
                        "VALUES (?, ?, ?, ?, ?, NULL, 'EXPECTED', 'ASN_MATCHING', 0)",
                UUID.randomUUID(),
                "EXT-NULL-" + UUID.randomUUID(),
                "ASN-NULL-" + UUID.randomUUID(),
                "WH-001",
                "Acme"
        );
        // Second row ensures hasNext=true so CursorCodec.encode is invoked on the NULL expected_arrival_date row
        jdbcTemplate.update(
                "INSERT INTO asn (id, external_id, asn_number, warehouse_id, vendor_name, expected_arrival_date, status, receiving_mode, version) " +
                        "VALUES (?, ?, ?, ?, ?, NULL, 'EXPECTED', 'ASN_MATCHING', 0)",
                UUID.randomUUID(),
                "EXT-NULL-" + UUID.randomUUID(),
                "ASN-NULL-" + UUID.randomUUID(),
                "WH-001",
                "Acme"
        );

        MvcTestResult res = mockMvcTester.get()
                .uri("/api/receiving-service/asns/v3/search?size=1")
                .with(HttpTestUtils.asUser(UserPrincipalMother.manager("WH-001")))
                .exchange();

        assertThat(res.getResponse().getStatus())
                .as("M-17: cursor pagination on nullable expected_arrival_date must return 200, not 500")
                .isEqualTo(HttpStatus.OK.value());
    }

    private String validAsnPayload(String warehouseId) {
        String lpn = "PAL-" + UUID.randomUUID().toString().substring(0, 8);
        return jsonMapper.writeValueAsString(new CreateAsnRequest(
                "EXT-" + UUID.randomUUID(),
                "ASN-" + UUID.randomUUID(),
                warehouseId,
                "Acme",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, "SKU-1", 5L))
        ));
    }
}
