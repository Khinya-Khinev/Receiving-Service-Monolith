package com.waregang.receiving_service.receivingprocess.adapter.web.goodsreceipt;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.waregang.receiving_service.common.internal.idempotency.IdempotencyInterceptor;
import com.waregang.receiving_service.common.internal.idempotency.WebMvcConfig;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.GoodsReceiptController;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto.StartReceivingRequest;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingResult;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.security.configuration.SecurityConfiguration;
import com.waregang.receiving_service.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receiving_service.test_utils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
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

    private static final String BASE_URL = "/api/receiving-service/goods-receipts";
    private static final UUID RECEIPT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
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
        CloseReceivingCommand expectedCommand = new CloseReceivingCommand(RECEIPT_ID, manager.id());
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
    void getReceiptDetails_existingReceiptId_returns200() {
        GoodsReceiptDetailsProjection projection = new GoodsReceiptDetailsProjection(
                List.of(new ReceivedUnitDetailsProjection("DEFAULT", "LPN-001", null)),
                List.of(new ReceivedContentDetailsProjection("LPN-001", "SKU-001", 5L))
        );
        when(queryService.getReceiptDetails(RECEIPT_ID)).thenReturn(projection);

        var bodyJson = mockMvcTester.get()
                .uri(BASE_URL + "/{receipt-id}/received-units", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        bodyJson.extractingPath("$.units[0].type").isEqualTo("DEFAULT");
        bodyJson.extractingPath("$.units[0].lpn").isEqualTo("LPN-001");
        bodyJson.extractingPath("$.contents[0].parentLpn").isEqualTo("LPN-001");
        bodyJson.extractingPath("$.contents[0].sku").isEqualTo("SKU-001");
        bodyJson.extractingPath("$.contents[0].quantity").isEqualTo(5);
    }
}
