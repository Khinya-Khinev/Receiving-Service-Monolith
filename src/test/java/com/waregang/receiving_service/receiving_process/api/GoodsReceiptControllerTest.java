package com.waregang.receiving_service.receiving_process.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.waregang.receiving_service.common.internal.idempotency.IdempotencyInterceptor;
import com.waregang.receiving_service.common.internal.idempotency.WebMvcConfig;
import com.waregang.receiving_service.security.internal.configuration.JwtAuthenticationFilter;
import com.waregang.receiving_service.security.internal.configuration.SecurityConfiguration;
import com.waregang.receiving_service.common.internal.model.ReceivingMode;
import com.waregang.receiving_service.receiving_process.internal.api.GoodsReceiptController;
import com.waregang.receiving_service.receiving_process.internal.api.dto.GoodsReceiptDetailsResponse;
import com.waregang.receiving_service.receiving_process.internal.api.dto.StartReceivingRequest;
import com.waregang.receiving_service.receiving_process.internal.api.dto.StartReceivingResponse;
import com.waregang.receiving_service.receiving_process.internal.application.GoodsReceiptService;
import com.waregang.receiving_service.receiving_process.internal.domain.GoodsReceiptDto;
import com.waregang.receiving_service.receiving_process.internal.domain.model.GoodsReceiptStatus;
import com.waregang.receiving_service.security.UserPrincipal;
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
import static org.mockito.Mockito.*;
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
                        JwtAuthenticationFilter.class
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

    @MockitoBean private GoodsReceiptService service;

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
        StartReceivingResponse response = new StartReceivingResponse(RECEIPT_ID, ReceivingMode.ASN_MATCHING);
        when(service.startReceiving(any(StartReceivingRequest.class), any(UserPrincipal.class))).thenReturn(response);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.receiptId").isEqualTo(RECEIPT_ID.toString());
                //.extractingPath("$.receivingMode").isEqualTo("ASN_MATCHING");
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

        verifyNoInteractions(service);
    }

    @Test
    void closeReceiving_validReceiptId_returns200() {
        doNothing().when(service).closeReceiving(any(UserPrincipal.class), eq(RECEIPT_ID));

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/{receipt-id}/closure", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.OK);

        verify(service).closeReceiving(any(UserPrincipal.class), eq(RECEIPT_ID));
    }

    @Test
    void getGoodsReceipts_validSort_returns200() {
        GoodsReceiptDto dto = new GoodsReceiptDto(
                RECEIPT_ID,
                GoodsReceiptStatus.OPEN,
                WAREHOUSE_ID,
                GATE_NUMBER,
                UUID.randomUUID(),
                ReceivingMode.ASN_MATCHING,
                null);
        when(service.findGoodsReceipts(any(UserPrincipal.class), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(dto)));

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

        verifyNoInteractions(service);
    }

    @Test
    void getReceiptDetails_existingReceiptId_returns200() {
        GoodsReceiptDetailsResponse response = new GoodsReceiptDetailsResponse(List.of(), List.of());
        when(service.getReceiptDetails(RECEIPT_ID)).thenReturn(response);

        mockMvcTester.get()
                .uri(BASE_URL + "/{receipt-id}/received-units", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }
}
