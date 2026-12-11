package com.waregang.receivingservice.receivingprocess.adapter.web.scanning;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.waregang.receivingservice.idempotency.internal.IdempotencyInterceptor;
import com.waregang.receivingservice.idempotency.internal.WebMvcConfig;
import com.waregang.receivingservice.common.ReceivingMode;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.ReceivingProcessController;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.ScanContentQuantityRequest;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.ReceivingQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerStatisticsProjection;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
                        SessionAuthenticationLoggingFilter.class
                }
        ))
@WithMockUser(authorities = "WORKER")
class ReceivingProcessControllerTest {

    private static final String BASE_URL = "/api/receiving-service/receiving-sessions/v2";
    private static final String V3_BASE_URL = "/api/receiving-service/receiving-sessions/v3";
    private static final UUID RECEIPT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ASN_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID UNIT_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 20L;
    private static final String WAREHOUSE_ID = "WH-001";

    @Autowired
    private MockMvcTester mockMvcTester;
    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private ReceivingProcessCommandService commandService;
    @MockitoBean
    private ReceivingQueryService queryService;

    private UserPrincipal worker;

    @BeforeEach
    void setSecurityContext() {
        worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(worker, null, worker.authorities()));
    }

    @Test
    void joinReceiving_validReceiptId_returns201() {
        when(commandService.joinReceiving(any(JoinReceivingCommand.class))).thenReturn(SESSION_ID);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/{receiptId}/joins", RECEIPT_ID)
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.workerSessionId").isEqualTo(SESSION_ID.toString());
    }

    @Test
    void scanHandlingUnit_validLpn_returns200() {
        when(commandService.scanHandlingUnit(any(ScanHandlingUnitCommand.class))).thenReturn("/" + LPN);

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
        doNothing().when(commandService).scanContent(any(ScanContentCommand.class));

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/scans/contents/{sku}", SKU)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void getBackToPreviousUnit_validRequest_returns200() {
        when(commandService.getBackToPreviousUnit(any(UserPrincipal.class))).thenReturn("/" + LPN);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/navigation/back")
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.currentUnitPath").isEqualTo("/" + LPN);
    }

    @Test
    void completeWorkerSession_validRequest_returns204() {
        doNothing().when(commandService).completeWorkerSession(any(UserPrincipal.class));

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL + "/completion")
                .assertThat()
                .hasStatus(HttpStatus.NO_CONTENT);

        verify(commandService).completeWorkerSession(any(UserPrincipal.class));
    }

    @Test
    void checkIfLpnInAsn_validLpn_returns200() {
        doNothing().when(queryService).checkIfLpnInAsn(any(UserPrincipal.class), eq(LPN));

        mockMvcTester.get()
                .uri(BASE_URL + "/validations/lpn/{lpn}", LPN)
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void checkIfSkuInAsn_validSku_returns200() {
        doNothing().when(queryService).checkIfSkuInAsn(any(UserPrincipal.class), eq(SKU));

        mockMvcTester.get()
                .uri(BASE_URL + "/validations/sku/{sku}", SKU)
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void getCurrentSessionInfo_activeSession_returns200() {
        WorkerSessionProjection projection = new WorkerSessionProjection(
                SESSION_ID, worker.id(), RECEIPT_ID, ASN_ID,
                WorkerReceivingSessionStatus.IN_PROCESS, ReceivingMode.ASN_MATCHING, "/" + LPN, UNIT_ID
        );
        when(queryService.getCurrentSession(worker.id())).thenReturn(projection);

        var bodyJson = mockMvcTester.get()
                .uri(BASE_URL + "/worker-sessions")
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        bodyJson.extractingPath("$.id").isEqualTo(SESSION_ID.toString());
        bodyJson.extractingPath("$.receiptId").isEqualTo(RECEIPT_ID.toString());
        bodyJson.extractingPath("$.currentUnitLpnPath").isEqualTo("/" + LPN);
    }

    @Test
    void getWorkerStatistics_validRequest_returns200() {
        when(queryService.getWorkerStatistics(eq(worker.id()), any(LocalDate.class)))
                .thenReturn(new WorkerStatisticsProjection(3L, 12L));

        var bodyJson = mockMvcTester.get()
                .uri(BASE_URL + "/daily-statistics")
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        bodyJson.extractingPath("$.receiptsReceived").isEqualTo(3);
        bodyJson.extractingPath("$.unitsScanned").isEqualTo(12);
    }

    @Test
    void scanAndValidateHandlingUnit_v3_validLpn_returns200() {
        when(commandService.scanAndValidateHandlingUnit(any(ScanHandlingUnitCommand.class))).thenReturn("/" + LPN);

        mockMvcTester.post().with(csrf())
                .uri(V3_BASE_URL + "/scans/{lpn}", LPN)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.currentUnitHierarchyPath").isEqualTo("/" + LPN);
    }

//    TODO: Re-enable once forceScanHandlingUnit endpoint is restored.
//    @Test
//    void forceScanHandlingUnit_v3_validLpn_returns200() {
//        when(commandService.forceScanHandlingUnit(any(ScanHandlingUnitCommand.class))).thenReturn("/" + LPN);
//
//        mockMvcTester.post().with(csrf())
//                .uri(V3_BASE_URL + "/scans/{lpn}/force", LPN)
//                .assertThat()
//                .hasStatus(HttpStatus.OK)
//                .bodyJson()
//                .extractingPath("$.currentUnitHierarchyPath").isEqualTo("/" + LPN);
//    }

    @Test
    void scanAndValidateContent_v3_validRequest_returns200() {
        ScanContentQuantityRequest request = new ScanContentQuantityRequest(QUANTITY);
        doNothing().when(commandService).scanAndValidateContent(any(ScanContentCommand.class));

        mockMvcTester.post().with(csrf())
                .uri(V3_BASE_URL + "/scans/contents/{sku}", SKU)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

//    TODO: Re-enable once forceScanContent endpoint is restored.
//    @Test
//    void forceScanContent_v3_validRequest_returns200() {
//        ScanContentQuantityRequest request = new ScanContentQuantityRequest(QUANTITY);
//        doNothing().when(commandService).forceScanContent(any(ScanContentCommand.class));
//
//        mockMvcTester.post().with(csrf())
//                .uri(V3_BASE_URL + "/scans/contents/{sku}/force", SKU)
//                .contentType(MediaType.APPLICATION_JSON)
//                .content(jsonMapper.writeValueAsString(request))
//                .assertThat()
//                .hasStatus(HttpStatus.OK);
//    }
}
