package com.waregang.receivingservice.receivingprocess;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto.StartReceivingRequest;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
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
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@AutoConfigureMockMvc
class GoodsReceiptControllerIT extends BaseIT {

    private static final String V2_URL = "/api/receiving-service/goods-receipts/v2";
    private static final String V3_URL = "/api/receiving-service/goods-receipts/v3";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;

    @Test
    void startListInspectAndCloseReceipt_fullHttpLifecycleAndRoleEnforcement() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String asnNumber = "ASN-" + suffix;
        String otherAsnNumber = "ASN-OTHER-" + suffix;
        String palletLpn = "PALLET-" + suffix;
        String boxLpn = "BOX-" + suffix;
        String sku = "SKU-" + suffix;

        asnCommandService.createAsn(asnRequest(asnNumber, WAREHOUSE_ID, palletLpn, boxLpn, sku).toCommand(), WAREHOUSE_ID);
        asnCommandService.createAsn(asnRequest(otherAsnNumber, "WH-999", "PAL-OTHER-" + suffix, "BOX-OTHER-" + suffix, sku).toCommand(), "WH-999");

        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal otherManager = UserPrincipalMother.manager("WH-999");
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);

        StartReceivingRequest startRequest = new StartReceivingRequest(asnNumber, "GATE-01", ReceivingMode.ASN_MATCHING);
        String startPayload = jsonMapper.writeValueAsString(startRequest);

        // Worker cannot open a goods receipt (403)
        mockMvcTester.post()
                .uri(V2_URL)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(startPayload)
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        // Manager from wrong warehouse gets 403 WAREHOUSE_MISMATCH
        mockMvcTester.post()
                .uri(V2_URL)
                .with(HttpTestUtils.asUser(otherManager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(startPayload)
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.warehouse-mismatch");

        // Manager from matching warehouse opens receipt (201)
        MvcTestResult startResult = mockMvcTester.post()
                .uri(V2_URL)
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(startPayload)
                .exchange();
        assertThat(startResult).hasStatus(HttpStatus.CREATED);
        UUID receiptId = UUID.fromString(
                jsonMapper.readTree(startResult.getResponse().getContentAsString()).get("receiptId").asString()
        );

        // Opening receipt for same ARRIVED ASN again returns 409 asn.illegal-state
        mockMvcTester.post()
                .uri(V2_URL)
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(startPayload)
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("asn.illegal-state");

        // Open receipt in WH-999 as well and confirm WH-001 listing only sees WH-001
        mockMvcTester.post()
                .uri(V2_URL)
                .with(HttpTestUtils.asUser(otherManager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(
                        new StartReceivingRequest(otherAsnNumber, "GATE-02", ReceivingMode.ASN_MATCHING)))
                .assertThat()
                .hasStatus(HttpStatus.CREATED);

        var listBody = mockMvcTester.get()
                .uri(V2_URL + "?status=OPEN")
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        listBody.extractingPath("$.totalElements").isEqualTo(1);
        listBody.extractingPath("$.content[0].id").isEqualTo(receiptId.toString());

        // Invalid sort property returns 400
        mockMvcTester.get()
                .uri(V2_URL + "?sort=badField,asc")
                .with(HttpTestUtils.asUser(manager))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        // Simulate active worker session & scanned items
        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(palletLpn, worker));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(boxLpn, worker));
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku, 7L, worker));

        // v2 details endpoint is MANAGER-only: WORKER denied 403, MANAGER allowed 200
        mockMvcTester.get()
                .uri(V2_URL + "/{receiptId}/received-units", receiptId)
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        var v2Details = mockMvcTester.get()
                .uri(V2_URL + "/{receiptId}/received-units", receiptId)
                .with(HttpTestUtils.asUser(manager))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        v2Details.extractingPath("$.units.length()").isEqualTo(2);
        v2Details.extractingPath("$.contents.length()").isEqualTo(1);

        // v3 received-units & contents accessible by WORKER
        MvcTestResult v3UnitsResult = mockMvcTester.get()
                .uri(V3_URL + "/{receiptId}/received-units?parent_lpn=pallet", receiptId)
                .with(HttpTestUtils.asUser(worker))
                .exchange();
        assertThat(v3UnitsResult).hasStatus(HttpStatus.OK);
        String boxUnitId = jsonMapper.readTree(v3UnitsResult.getResponse().getContentAsString())
                .get("content").get(0).get("id").asString();

        var contentsBody = mockMvcTester.get()
                .uri(V3_URL + "/{receiptId}/received-units/{unitId}/contents", receiptId, boxUnitId)
                .with(HttpTestUtils.asUser(worker))
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();
        contentsBody.extractingPath("$[0].sku").isEqualTo(sku);
        contentsBody.extractingPath("$[0].quantity").isEqualTo(7);

        // Missing unit returns 404
        mockMvcTester.get()
                .uri(V3_URL + "/{receiptId}/received-units/{unitId}/contents", receiptId, UUID.randomUUID())
                .with(HttpTestUtils.asUser(manager))
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("receiving.unit-not-found");

        // Wrong warehouse manager denied 409 WAREHOUSE_MISMATCH on receipt details, units, contents
        mockMvcTester.get()
                .uri(V2_URL + "/{receiptId}/received-units", receiptId)
                .with(HttpTestUtils.asUser(otherManager))
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("receiving.warehouse-mismatch");

        mockMvcTester.get()
                .uri(V3_URL + "/{receiptId}/received-units", receiptId)
                .with(HttpTestUtils.asUser(otherManager))
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("receiving.warehouse-mismatch");

        mockMvcTester.get()
                .uri(V3_URL + "/{receiptId}/received-units/{unitId}/contents", receiptId, boxUnitId)
                .with(HttpTestUtils.asUser(otherManager))
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("receiving.warehouse-mismatch");

        // Closing while worker session is IN_PROCESS fails with 409
        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/closure", receiptId)
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("goods-receipt.invalid-state");

        // Worker cannot close receipt (403); wrong-warehouse manager gets 409 WAREHOUSE_MISMATCH
        receivingProcessCommandService.completeWorkerSession(worker);
        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/closure", receiptId)
                .with(HttpTestUtils.asUser(worker))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/closure", receiptId)
                .with(HttpTestUtils.asUser(otherManager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("receiving.warehouse-mismatch");

        // Manager closes receipt (200), then closing again fails 409
        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/closure", receiptId)
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.OK);

        mockMvcTester.post()
                .uri(V2_URL + "/{receiptId}/closure", receiptId)
                .with(HttpTestUtils.asUser(manager))
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .assertThat()
                .hasStatus(HttpStatus.CONFLICT);
    }

    private static CreateAsnRequest asnRequest(
            String asnNumber,
            String warehouseId,
            String palletLpn,
            String boxLpn,
            String sku
    ) {
        return new CreateAsnRequest(
                "EXT-" + asnNumber,
                asnNumber,
                warehouseId,
                "Acme Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(
                        new CreateUnitRequest("PALLET", palletLpn, null),
                        new CreateUnitRequest("BOX", boxLpn, palletLpn)
                ),
                List.of(new CreateContentRequest(boxLpn, sku, 7L))
        );
    }
}
