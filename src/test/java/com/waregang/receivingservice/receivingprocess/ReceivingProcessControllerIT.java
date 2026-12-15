package com.waregang.receivingservice.receivingprocess;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.ScanContentQuantityRequest;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import com.waregang.receivingservice.testutils.security.HttpTestUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@AutoConfigureMockMvc
class ReceivingProcessControllerIT extends BaseIT {

    private static final String V2_URL = "/api/receiving-service/receiving-sessions/v2";
    private static final String V3_URL = "/api/receiving-service/receiving-sessions/v3";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @Test
    void fullV3ReceivingSessionFlow_joinsScansValidatesNavigatesCompletesAndEnforcesRoles() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String asnNumber = "ASN-" + suffix;
        String palletLpn = "PALLET-" + suffix;
        String boxLpn = "BOX-" + suffix;
        String sku = "SKU-" + suffix;

        UUID asnId = asnCommandService.createAsn(new CreateAsnRequest(
                "EXT-" + suffix,
                asnNumber,
                WAREHOUSE_ID,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", palletLpn, null),
                        new CreateUnitRequest("BOX", boxLpn, palletLpn)
                ),
                List.of(new CreateContentRequest(boxLpn, sku, 10L))
        ).toCommand(), WAREHOUSE_ID);

        UserPrincipal manager = UserPrincipalMother.managerOnly(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        UserPrincipal wrongWarehouseWorker = UserPrincipalMother.worker("WH-999");

        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand(asnNumber, "GATE-01", ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();

        // Unauthenticated -> 401; MANAGER-only (without WORKER) -> 403
        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/joins", receiptId)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.UNAUTHORIZED);

        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/joins", receiptId)
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        // Wrong warehouse worker -> 409 WAREHOUSE_MISMATCH
        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/joins", receiptId)
                .with(HttpTestUtils.asUser(wrongWarehouseWorker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("receiving.warehouse-mismatch");

        // Worker joins receiving session -> 201
        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/joins", receiptId)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.workerSessionId").isNotNull();

        // Joining again -> 409 WORKER_ALREADY_JOINED
        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/joins", receiptId)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("worker-session.already-joined");

        // Scanning content before any unit -> 409 EMPTY_LPN_NOT_ALLOWED
        String contentBody = jsonMapper.writeValueAsString(new ScanContentQuantityRequest(5L));
        mockMvcTester.post()
                .uri(V3_URL + "/scans/contents/{sku}", sku)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(contentBody)
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("receiving.mode-constraint");

        // LPN & SKU pre-validation endpoints
        mockMvcTester.get()
                .uri(V2_URL + "/validations/lpn/{lpn}", palletLpn)
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.OK);

        mockMvcTester.get()
                .uri(V2_URL + "/validations/lpn/{lpn}", "UNKNOWN-LPN")
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.lpn-not-in-asn");

        mockMvcTester.get()
                .uri(V2_URL + "/validations/sku/{sku}", sku)
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.OK);

        mockMvcTester.get()
                .uri(V2_URL + "/validations/sku/{sku}", "UNKNOWN-SKU")
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.sku-not-in-asn");

        // v3 scan invalid LPN -> 409 LPN_NOT_IN_ASN
        mockMvcTester.post()
                .uri(V3_URL + "/scans/{lpn}", "UNKNOWN-LPN")
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.lpn-not-in-asn");

        // v3 scan pallet and nested box
        mockMvcTester.post()
                .uri(V3_URL + "/scans/{lpn}", palletLpn)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.currentUnitHierarchyPath").isEqualTo("/" + palletLpn);

        mockMvcTester.post()
                .uri(V3_URL + "/scans/{lpn}", boxLpn)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.currentUnitHierarchyPath").isEqualTo("/" + palletLpn + "/" + boxLpn);

        // Scanning an already-scanned LPN in the same receipt -> 409 scanning.duplicate-lpn (uq_receipt_lpn)
        mockMvcTester.post()
                .uri(V3_URL + "/scans/{lpn}", boxLpn)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("scanning.duplicate-lpn");

        // Duplicate LPN in same receipt hits uq_receipt_lpn -> 409
        mockMvcTester.post()
                .uri(V3_URL + "/scans/{lpn}", boxLpn)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT);

        // v3 scan invalid SKU -> 409 SKU_NOT_IN_ASN; valid SKU -> 200
        mockMvcTester.post()
                .uri(V3_URL + "/scans/contents/{sku}", "UNKNOWN-SKU")
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(contentBody)
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.sku-not-in-asn");

        mockMvcTester.post()
                .uri(V3_URL + "/scans/contents/{sku}", sku)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(contentBody)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .body().isEmpty();

        // Check active worker session info
        var sessionBody = mockMvcTester.get()
                .uri(V2_URL + "/worker-sessions")
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        sessionBody.extractingPath("$.asnId").isEqualTo(asnId.toString());
        sessionBody.extractingPath("$.receiptId").isEqualTo(receiptId.toString());
        sessionBody.extractingPath("$.status").isEqualTo("IN_PROCESS");
        sessionBody.extractingPath("$.currentUnitLpnPath").isEqualTo("/" + palletLpn + "/" + boxLpn);

        // Navigate back to pallet
        mockMvcTester.post()
                .uri(V2_URL + "/navigation/back")
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.currentUnitPath").isEqualTo("/" + palletLpn);

        // Complete worker session -> 204
        mockMvcTester.post()
                .uri(V2_URL + "/completion")
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.NO_CONTENT)
                .body().isEmpty();

        // Daily statistics reflect completed session and scanned units
        var statsBody = mockMvcTester.get()
                .uri(V2_URL + "/daily-statistics")
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        statsBody.extractingPath("$.receiptsReceived").isEqualTo(1);
        statsBody.extractingPath("$.unitsScanned").isEqualTo(2);
    }
}
