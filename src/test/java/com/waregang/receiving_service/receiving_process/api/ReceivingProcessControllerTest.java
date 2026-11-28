package com.waregang.receiving_service.receiving_process.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.waregang.receiving_service.common.internal.idempotency.IdempotencyInterceptor;
import com.waregang.receiving_service.common.internal.idempotency.WebMvcConfig;
import com.waregang.receiving_service.security.internal.configuration.JwtAuthenticationFilter;
import com.waregang.receiving_service.security.internal.configuration.SecurityConfiguration;
import com.waregang.receiving_service.receiving_process.internal.api.ReceivingProcessController;
import com.waregang.receiving_service.receiving_process.internal.api.dto.*;
import com.waregang.receiving_service.receiving_process.internal.application.ReceivingProcessService;
import com.waregang.receiving_service.security.UserPrincipal;
import com.waregang.receiving_service.test_utils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
@WebMvcTest(controllers = ReceivingProcessController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        WebMvcConfig.class,
                        IdempotencyInterceptor.class,
                        SecurityConfiguration.class,
                        JwtAuthenticationFilter.class
                }
        ))
@WithMockUser(authorities = "WORKER")
class ReceivingProcessControllerTest {

    private static final String BASE_URL = ReceivingProcessController.BASE_URL;
    private static final UUID RECEIPT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 20L;
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;

    @MockitoBean private ReceivingProcessService service;

    private UserPrincipal worker;

    @BeforeEach
    void setSecurityContext() {
        worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(worker, null, worker.authorities()));
    }

    @Test
    void joinReceiving_validReceiptId_returns201() {
        JoinReceivingResponse response = new JoinReceivingResponse(SESSION_ID);
        when(service.joinReceiving(any(UserPrincipal.class), eq(RECEIPT_ID))).thenReturn(response);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/{receiptId}/joins", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.workerSessionId").isEqualTo(SESSION_ID.toString());
    }

    @Test
    void scanHandlingUnit_validLpn_returns200() {
        ScanHandlingUnitResponse response = new ScanHandlingUnitResponse("/" + LPN);
        when(service.scanHandlingUnit(any(ScanHandlingUnitRequest.class), any(UserPrincipal.class))).thenReturn(response);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/scans/{lpn}", LPN)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.currentUnitHierarchyPath").isEqualTo("/" + LPN);
    }

    @Test
    void receiveContent_validRequest_returns200() {
        ScanContentQuantityRequest request = new ScanContentQuantityRequest(QUANTITY);
        ScanContentResponse response = new ScanContentResponse();
        when(service.scanContent(any(ScanContentRequest.class), any(UserPrincipal.class))).thenReturn(response);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/scans/contents/{sku}", SKU)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void getBackToPreviousUnit_validRequest_returns200() {
        NavigationBackResponse response = new NavigationBackResponse("/" + LPN);
        when(service.getBackToPreviousUnit(any(UserPrincipal.class))).thenReturn(response);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/navigation/back")
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.currentUnitPath").isEqualTo("/" + LPN);
    }

    @Test
    void completeWorkerSession_validRequest_returns204() {
        doNothing().when(service).completeWorkerSession(any(UserPrincipal.class));

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/completion")
                .assertThat()
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(service).completeWorkerSession(any(UserPrincipal.class));
    }
}
