package com.waregang.receivingservice.receivingprocess.adapter.web.goodsreceipt;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.ValidationErrorCode;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyInterceptor;
import com.waregang.receivingservice.idempotency.internal.config.WebMvcConfig;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.GoodsReceiptController;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto.StartReceivingRequest;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingResult;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.security.configuration.SecurityConfiguration;
import com.waregang.receivingservice.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
@WebMvcTest(controllers = GoodsReceiptController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        WebMvcConfig.class,
                        IdempotencyInterceptor.class,
                        SecurityConfiguration.class,
                        SessionAuthenticationLoggingFilter.class
                }
        ))
@WithMockUser(authorities = "MANAGER")
class GoodsReceiptControllerTest {

    private static final String BASE_URL = "/api/receiving-service/goods-receipts/v2";
    private static final String V3_BASE_URL = "/api/receiving-service/goods-receipts/v3";
    private static final UUID RECEIPT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID UNIT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String ASN_NUMBER = "ASN-001";
    private static final String GATE_NUMBER = "GATE-01";
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;

    @MockitoBean private GoodsReceiptCommandService commandService;
    @MockitoBean private GoodsReceiptQueryService queryService;

    private UserPrincipal manager;

    @BeforeEach
    void setSecurityContext() {
        manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(manager, null, manager.authorities()));
    }

    @Test
    void startReceiving_validRequest_returns201() {
        StartReceivingRequest request = new StartReceivingRequest(ASN_NUMBER, GATE_NUMBER, ReceivingMode.ASN_MATCHING);
        StartReceivingResult result = new StartReceivingResult(RECEIPT_ID, ReceivingMode.ASN_MATCHING);
        when(commandService.startReceiving(any(StartReceivingCommand.class))).thenReturn(result);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.receiptId").isEqualTo(RECEIPT_ID.toString());

        verify(commandService).startReceiving(new StartReceivingCommand(
                ASN_NUMBER,
                GATE_NUMBER,
                ReceivingMode.ASN_MATCHING,
                manager.id(),
                WAREHOUSE_ID
        ));
    }

    @Test
    void startReceiving_invalidRequest_returns400() {
        StartReceivingRequest invalidRequest = new StartReceivingRequest("", "", null);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(invalidRequest))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void closeReceiving_validReceiptId_returns200() {
        CloseReceivingCommand expectedCommand = new CloseReceivingCommand(RECEIPT_ID, manager.id(), WAREHOUSE_ID);
        doNothing().when(commandService).closeReceiving(expectedCommand);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/{receipt-id}/closure", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.OK);

        verify(commandService).closeReceiving(expectedCommand);
    }

    @Test
    void getGoodsReceipts_validSort_returns200() {
        GoodsReceiptSummaryProjection projection = new GoodsReceiptSummaryProjection(
                RECEIPT_ID,
                GoodsReceiptStatus.OPEN,
                WAREHOUSE_ID,
                GATE_NUMBER,
                UUID.randomUUID(),
                ReceivingMode.ASN_MATCHING,
                null);
        when(queryService.findGoodsReceipts(
                eq(new GoodsReceiptSearchCriteria(WAREHOUSE_ID, GoodsReceiptStatus.OPEN)),
                any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(projection)));

        mockMvcTester.get()
                .uri(BASE_URL + "?sort=gateNumber,asc&status=OPEN")
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.content[0].id").isEqualTo(RECEIPT_ID.toString());
    }

    @Test
    void getGoodsReceipts_invalidSortProperty_returns400() {
        mockMvcTester.get()
                .uri(BASE_URL + "?sort=invalidProperty,asc")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void getGoodsReceiptsCursor_v3_validParams_returns200() {
        GoodsReceiptSummaryProjection projection = new GoodsReceiptSummaryProjection(
                RECEIPT_ID,
                GoodsReceiptStatus.OPEN,
                WAREHOUSE_ID,
                GATE_NUMBER,
                UUID.randomUUID(),
                ReceivingMode.ASN_MATCHING,
                null);
        when(queryService.findGoodsReceiptsCursor(
                new GoodsReceiptSearchCriteria(WAREHOUSE_ID, GoodsReceiptStatus.OPEN),
                Sort.by(Sort.Order.asc("gateNumber")),
                5,
                "cur-1"))
                .thenReturn(new CursorPageResponse<>(List.of(projection), "cur-2", true, 5));

        var bodyJson = mockMvcTester.get()
                .uri(V3_BASE_URL + "?cursor=cur-1&size=5&sort=gateNumber,asc&status=OPEN")
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        bodyJson.extractingPath("$.content[0].id").isEqualTo(RECEIPT_ID.toString());
        bodyJson.extractingPath("$.nextCursor").isEqualTo("cur-2");
        bodyJson.extractingPath("$.hasNext").isEqualTo(true);
        bodyJson.extractingPath("$.size").isEqualTo(5);
    }

    @Test
    void getGoodsReceiptsCursor_v3_invalidSortOrSize_returns400() {
        mockMvcTester.get().uri(V3_BASE_URL + "?sort=invalidProperty,asc").assertThat().hasStatus(HttpStatus.BAD_REQUEST);
        mockMvcTester.get().uri(V3_BASE_URL + "?size=0").assertThat().hasStatus(HttpStatus.BAD_REQUEST);
        mockMvcTester.get().uri(V3_BASE_URL + "?size=101").assertThat().hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void getGoodsReceiptsCursor_v3_invalidCursor_returns400() {
        when(queryService.findGoodsReceiptsCursor(
                eq(new GoodsReceiptSearchCriteria(WAREHOUSE_ID, null)),
                any(Sort.class),
                eq(10),
                eq("bad")))
                .thenThrow(AppException.of(ValidationErrorCode.INVALID_CURSOR));

        mockMvcTester.get()
                .uri(V3_BASE_URL + "?cursor=bad")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("validation.invalid_cursor");
    }

    @Test
    void getReceiptDetails_existingReceiptId_returns200() {
        GoodsReceiptDetailsProjection projection = new GoodsReceiptDetailsProjection(
                List.of(new ReceivedUnitDetailsProjection(UNIT_ID, "LPN-001", null)),
                List.of(new ReceivedContentDetailsProjection("LPN-001", "SKU-001", 5L))
        );
        when(queryService.getReceiptDetails(RECEIPT_ID, WAREHOUSE_ID)).thenReturn(projection);

        var bodyJson = mockMvcTester.get()
                .uri(BASE_URL + "/{receipt-id}/received-units", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        bodyJson.extractingPath("$.units[0].id").isEqualTo(UNIT_ID.toString());
        bodyJson.extractingPath("$.units[0].lpn").isEqualTo("LPN-001");
        bodyJson.extractingPath("$.contents[0].parentLpn").isEqualTo("LPN-001");
        bodyJson.extractingPath("$.contents[0].sku").isEqualTo("SKU-001");
        bodyJson.extractingPath("$.contents[0].quantity").isEqualTo(5);
    }

    @Test
    void getReceivedUnits_v3_validParams_returns200() {
        ReceivedUnitDetailsProjection unit = new ReceivedUnitDetailsProjection(UNIT_ID, "LPN-002", "LPN-001");
        when(queryService.getReceivedUnits(eq(RECEIPT_ID), eq("LPN-001"), any(Sort.class), eq(10), eq("cur-1"), eq(WAREHOUSE_ID)))
                .thenReturn(new CursorPageResponse<>(List.of(unit), "cur-2", true, 10));

        var bodyJson = mockMvcTester.get()
                .uri(V3_BASE_URL + "/{receipt-id}/received-units?cursor=cur-1&size=10&parent_lpn=LPN-001&sort=lpn,asc", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        bodyJson.extractingPath("$.content[0].id").isEqualTo(UNIT_ID.toString());
        bodyJson.extractingPath("$.content[0].lpn").isEqualTo("LPN-002");
        bodyJson.extractingPath("$.content[0].parentLpn").isEqualTo("LPN-001");
        bodyJson.extractingPath("$.nextCursor").isEqualTo("cur-2");
        bodyJson.extractingPath("$.hasNext").isEqualTo(true);
        bodyJson.extractingPath("$.size").isEqualTo(10);
    }

    @Test
    void getReceivedUnits_v3_sizeOutOfBounds_returns400() {
        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{receipt-id}/received-units?size=0", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);
        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{receipt-id}/received-units?size=101", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void getReceivedUnitContents_v3_existingUnit_returns200() {
        when(queryService.getReceivedUnitContents(RECEIPT_ID, UNIT_ID, WAREHOUSE_ID))
                .thenReturn(List.of(new SkuQuantityDto("SKU-001", 5L)));

        var bodyJson = mockMvcTester.get()
                .uri(V3_BASE_URL + "/{receipt-id}/received-units/{unit_id}/contents", RECEIPT_ID, UNIT_ID)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        bodyJson.extractingPath("$[0].sku").isEqualTo("SKU-001");
        bodyJson.extractingPath("$[0].quantity").isEqualTo(5);
    }
}
