package com.waregang.receivingservice.advancedshippingnotice.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.AdvancedShippingNoticeController;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnUnitSearchCriteria;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnDetailsProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnExtendedSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.common.ValidationErrorCode;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyInterceptor;
import com.waregang.receivingservice.idempotency.internal.config.WebMvcConfig;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receivingservice.security.configuration.SecurityConfiguration;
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

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
@WebMvcTest(controllers = AdvancedShippingNoticeController.class,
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
class AdvancedShippingNoticeControllerTest {

    private static final String BASE_URL = "/api/receiving-service/asns";
    private static final String V2_BASE_URL = BASE_URL + "/v2";
    private static final String V3_BASE_URL = BASE_URL + "/v3";
    private static final UUID ASN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID UNIT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID NON_EXISTENT_ASN_ID = UUID.fromString("99999999-9999-9999-9999-999999999999");
    private static final String EXTERNAL_ID = "EXT-001";
    private static final String ASN_NUMBER = "ASN-001";
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String VENDOR_NAME = "Acme Supplies";
    private static final String LPN = "LPN-100";
    private static final String SKU = "SKU-200";
    private static final Long QUANTITY = 50L;
    private static final Instant FUTURE_DATE = Instant.parse("2030-01-15T10:00:00Z");
    private static final Instant PAST_DATE = Instant.parse("2020-01-01T10:00:00Z");
    private static final Instant PAST_TO_DATE = Instant.parse("2020-01-10T10:00:00Z");

    @Autowired
    private MockMvcTester mockMvcTester;
    @Autowired
    private JsonMapper jsonMapper;

    @MockitoBean
    private AsnCommandService commandService;
    @MockitoBean
    private AsnQueryService queryService;

    @BeforeEach
    void setSecurityContext() {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(manager, null, manager.authorities()));
    }

    @Test
    void createAsn_validRequest_returns201() {
        CreateAsnRequest request = givenValidCreateAsnRequest();
        when(commandService.createAsn(any(CreateAsnCommand.class), eq(WAREHOUSE_ID))).thenReturn(ASN_ID);

        mockMvcTester.post().with(csrf())
                .uri(V2_BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.asnId").isEqualTo(ASN_ID.toString());
    }

    @Test
    void createAsn_warehouseMismatch_returns403() {
        CreateAsnRequest request = givenValidCreateAsnRequest();
        when(commandService.createAsn(any(CreateAsnCommand.class), eq(WAREHOUSE_ID)))
                .thenThrow(AppException.of(AsnErrorCode.WAREHOUSE_MISMATCH));

        mockMvcTester.post().with(csrf())
                .uri(V2_BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void createAsn_invalidRequest_returns400() {
        CreateAsnRequest invalidRequest = givenInvalidCreateAsnRequest();

        mockMvcTester.post().with(csrf())
                .uri(V2_BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(invalidRequest))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void createAsn_cyclicHandlingUnits_returns400AndNeverCallsServices() {
        CreateAsnRequest cyclicRequest = new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(
                        new CreateUnitRequest("PALLET", "ROOT", null),
                        new CreateUnitRequest("BOX", "BOX-A", "BOX-B"),
                        new CreateUnitRequest("BOX", "BOX-B", "BOX-A")
                ),
                List.of(
                        new CreateContentRequest("ROOT", SKU, 1L),
                        new CreateContentRequest("BOX-A", SKU, 2L),
                        new CreateContentRequest("BOX-B", SKU, 3L)
                )
        );

        mockMvcTester.post().with(csrf())
                .uri(V2_BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(cyclicRequest))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void getAsnsWithFilters_futureFromDate_returns200() {
        when(queryService.search(any(Pageable.class), any(AsnSearchCriteria.class)))
                .thenReturn(new PageImpl<>(List.of(givenAsnSummaryProjection())));

        mockMvcTester.get()
                .uri(V2_BASE_URL + "/search?from_date=" + FUTURE_DATE)
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void getAsnsWithFilters_equalFromAndToDate_returns200() {
        when(queryService.search(any(Pageable.class), any(AsnSearchCriteria.class)))
                .thenReturn(new PageImpl<>(List.of(givenAsnSummaryProjection())));

        mockMvcTester.get()
                .uri(V2_BASE_URL + "/search?from_date=" + PAST_DATE + "&to_date=" + PAST_DATE)
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void getAsnsWithFilters_validParams_returns200() {
        AsnSummaryProjection projection = givenAsnSummaryProjection();
        when(queryService.search(any(Pageable.class), any(AsnSearchCriteria.class)))
                .thenReturn(new PageImpl<>(List.of(projection)));

        var body = mockMvcTester.get()
                .uri(V2_BASE_URL + "/search?page=0&size=10&from_date=" + PAST_DATE + "&to_date=" + PAST_TO_DATE + "&status=EXPECTED&vendor=" + VENDOR_NAME)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        verify(queryService).search(any(Pageable.class), eq(new AsnSearchCriteria(
                PAST_DATE, PAST_TO_DATE, AdvancedShippingNoticeStatus.EXPECTED, VENDOR_NAME, WAREHOUSE_ID
        )));
        body.extractingPath("$.content[0].id").isEqualTo(ASN_ID.toString());
        body.extractingPath("$.content[0].asnNumber").isEqualTo(ASN_NUMBER);
    }

    @Test
    void getAsnsWithFilters_invalidSortProperty_returns400() {
        mockMvcTester.get()
                .uri(V2_BASE_URL + "/search?sort=forbiddenProperty,asc")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsnsWithFilters_invalidDateRange_returns400() {
        mockMvcTester.get()
                .uri(V2_BASE_URL + "/search?from_date=" + PAST_TO_DATE + "&to_date=" + PAST_DATE)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsnsWithFilters_vendorNameExceedsMaxLength_returns400() {
        String longVendor = "V".repeat(51);

        mockMvcTester.get()
                .uri(V2_BASE_URL + "/search?vendor=" + longVendor)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void searchAsnsCursor_v3_validParams_returns200() {
        AsnSummaryProjection projection = givenAsnSummaryProjection();
        when(queryService.searchCursor(any(AsnSearchCriteria.class), any(Sort.class), eq(5), eq("cur-1")))
                .thenReturn(new CursorPageResponse<>(List.of(projection), "cur-2", true, 5));

        var body = mockMvcTester.get()
                .uri(V3_BASE_URL + "/search?cursor=cur-1&size=5&sort=vendorName,asc&status=EXPECTED&vendor=" + VENDOR_NAME)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        verify(queryService).searchCursor(
                new AsnSearchCriteria(null, null, AdvancedShippingNoticeStatus.EXPECTED, VENDOR_NAME, WAREHOUSE_ID),
                Sort.by(Sort.Order.asc("vendorName")),
                5,
                "cur-1"
        );
        body.extractingPath("$.content[0].id").isEqualTo(ASN_ID.toString());
        body.extractingPath("$.nextCursor").isEqualTo("cur-2");
        body.extractingPath("$.hasNext").isEqualTo(true);
        body.extractingPath("$.size").isEqualTo(5);
    }

    @Test
    void searchAsnsCursor_v3_sizeOutOfBoundsOrActualSort_returns400() {
        mockMvcTester.get().uri(V3_BASE_URL + "/search?size=0").assertThat().hasStatus(HttpStatus.BAD_REQUEST);
        mockMvcTester.get().uri(V3_BASE_URL + "/search?size=101").assertThat().hasStatus(HttpStatus.BAD_REQUEST);
        mockMvcTester.get().uri(V3_BASE_URL + "/search?sort=arrivalTimeline.actual,desc").assertThat().hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void searchAsnsCursor_v3_invalidCursor_returns400() {
        when(queryService.searchCursor(any(AsnSearchCriteria.class), any(Sort.class), eq(10), eq("bad")))
                .thenThrow(AppException.of(ValidationErrorCode.INVALID_CURSOR));

        mockMvcTester.get()
                .uri(V3_BASE_URL + "/search?cursor=bad")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("validation.invalid_cursor");
    }

    @Test
    void getAsn_v2_existingId_returns200() {
        AsnSummaryProjection projection = givenAsnSummaryProjection();
        when(queryService.getById(ASN_ID, WAREHOUSE_ID)).thenReturn(projection);

        var body = assertThat(mockMvcTester.get().uri(V2_BASE_URL + "/{asn_id}", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.id").isEqualTo(ASN_ID.toString());
        body.extractingPath("$.asnNumber").isEqualTo(ASN_NUMBER);
        body.extractingPath("$.vendorName").isEqualTo(VENDOR_NAME);
    }

    @Test
    void getAsn_v2_nonExistentId_returns404() {
        when(queryService.getById(NON_EXISTENT_ASN_ID, WAREHOUSE_ID))
                .thenThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND).with("asn_id", NON_EXISTENT_ASN_ID));

        mockMvcTester.get().uri(V2_BASE_URL + "/{asn_id}", NON_EXISTENT_ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void getAsn_v2_invalidUuid_returns400() {
        mockMvcTester.get().uri(V2_BASE_URL + "/invalid-uuid")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsnSummary_v3_existingId_returns200() {
        AsnExtendedSummaryProjection projection = givenAsnExtendedSummaryProjection();
        when(queryService.getSummaryById(ASN_ID, WAREHOUSE_ID)).thenReturn(projection);

        var body = assertThat(mockMvcTester.get().uri(V3_BASE_URL + "/{asn_id}/summary", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.id").isEqualTo(ASN_ID.toString());
        body.extractingPath("$.asnNumber").isEqualTo(ASN_NUMBER);
        body.extractingPath("$.totalHandlingUnits").isEqualTo(5);
        body.extractingPath("$.receivedHandlingUnits").isEqualTo(3);
        body.extractingPath("$.totalQty").isEqualTo(100);
        body.extractingPath("$.receivedQty").isEqualTo(60);
    }

    @Test
    void getAsnSummary_v3_nonExistentId_returns404() {
        when(queryService.getSummaryById(NON_EXISTENT_ASN_ID, WAREHOUSE_ID))
                .thenThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND).with("asn_id", NON_EXISTENT_ASN_ID));

        mockMvcTester.get().uri(V3_BASE_URL + "/{asn_id}/summary", NON_EXISTENT_ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void getAsnDetails_v2_existingId_returns200() {
        AsnDetailsProjection detailsProjection = givenAsnDetailsProjection();
        when(queryService.getAsnDetails(ASN_ID, WAREHOUSE_ID)).thenReturn(detailsProjection);

        var body = assertThat(mockMvcTester.get().uri(V2_BASE_URL + "/{asn_id}/handling-units", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.units[0].id").isEqualTo(UNIT_ID.toString());
        body.extractingPath("$.units[0].type").isEqualTo("DEFAULT");
        body.extractingPath("$.units[0].lpn").isEqualTo(LPN);
        body.extractingPath("$.contents[0].parentLpn").isEqualTo(LPN);
        body.extractingPath("$.contents[0].sku").isEqualTo(SKU);
        body.extractingPath("$.contents[0].quantity").isEqualTo(QUANTITY.intValue());
    }

    @Test
    void getAsnDetails_v2_nonExistentId_returns404() {
        when(queryService.getAsnDetails(NON_EXISTENT_ASN_ID, WAREHOUSE_ID))
                .thenThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND).with("asn_id", NON_EXISTENT_ASN_ID));

        mockMvcTester.get().uri(V2_BASE_URL + "/{asn_id}/handling-units", NON_EXISTENT_ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void getHandlingUnits_v3_validParams_returns200() {
        AsnUnitProjection unitProjection = new AsnUnitProjection(UNIT_ID, HandlingUnitType.PALLET, LPN, "PARENT-001");
        when(queryService.getHandlingUnits(any(UUID.class), any(AsnUnitSearchCriteria.class), any(Sort.class), eq(10), eq("cur-0"), eq(WAREHOUSE_ID)))
                .thenReturn(new CursorPageResponse<>(List.of(unitProjection), "cur-1", true, 10));

        var body = assertThat(mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units?cursor=cur-0&size=10&type=PALLET&parent_lpn=PARENT-001&sort=lpn,asc", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.content[0].id").isEqualTo(UNIT_ID.toString());
        body.extractingPath("$.content[0].type").isEqualTo("PALLET");
        body.extractingPath("$.content[0].lpn").isEqualTo(LPN);
        body.extractingPath("$.content[0].parentLpn").isEqualTo("PARENT-001");
        body.extractingPath("$.nextCursor").isEqualTo("cur-1");
        body.extractingPath("$.hasNext").isEqualTo(true);
        body.extractingPath("$.size").isEqualTo(10);
    }

    @Test
    void getHandlingUnits_v3_invalidSortProperty_returns400() {
        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units?sort=forbidden,asc", ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getHandlingUnits_v3_sizeExceedsMaxOrZero_returns400() {
        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units?size=0", ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);
        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units?size=101", ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getHandlingUnits_v3_parentLpnExceedsMaxLength_returns400() {
        String longParentLpn = "P".repeat(51);

        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units?parent_lpn=" + longParentLpn, ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getHandlingUnits_v3_nonExistentAsn_returns404() {
        when(queryService.getHandlingUnits(any(UUID.class), any(AsnUnitSearchCriteria.class), any(Sort.class), eq(10), eq(null), eq(WAREHOUSE_ID)))
                .thenThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND).with("asn_id", NON_EXISTENT_ASN_ID));

        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units", NON_EXISTENT_ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void getHandlingUnitContents_v3_existingUnit_returns200() {
        when(queryService.getHandlingUnitContents(ASN_ID, UNIT_ID, WAREHOUSE_ID))
                .thenReturn(List.of(new SkuQuantityDto(SKU, QUANTITY)));

        var body = assertThat(mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units/{unit_id}/contents", ASN_ID, UNIT_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$[0].sku").isEqualTo(SKU);
        body.extractingPath("$[0].quantity").isEqualTo(QUANTITY.intValue());
    }

    @Test
    void getHandlingUnitContents_v3_nonExistentUnit_returns404() {
        when(queryService.getHandlingUnitContents(ASN_ID, UNIT_ID, WAREHOUSE_ID))
                .thenThrow(AppException.of(AsnErrorCode.HANDLING_UNIT_NOT_FOUND)
                        .with("asn_id", ASN_ID)
                        .with("unit_id", UNIT_ID));

        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units/{unit_id}/contents", ASN_ID, UNIT_ID)
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void getHandlingUnitContents_v3_invalidUnitUuid_returns400() {
        mockMvcTester.get()
                .uri(V3_BASE_URL + "/{asn_id}/handling-units/invalid-uuid/contents", ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    private CreateAsnRequest givenValidCreateAsnRequest() {
        return new CreateAsnRequest(
                EXTERNAL_ID,
                ASN_NUMBER,
                WAREHOUSE_ID,
                VENDOR_NAME,
                FUTURE_DATE,
                List.of(new CreateUnitRequest("DEFAULT", LPN, null)),
                List.of(new CreateContentRequest(LPN, SKU, QUANTITY))
        );
    }

    private CreateAsnRequest givenInvalidCreateAsnRequest() {
        return new CreateAsnRequest(
                "",
                "",
                "",
                "",
                null,
                List.of(),
                List.of()
        );
    }

    private AsnSummaryProjection givenAsnSummaryProjection() {
        return new AsnSummaryProjection(
                ASN_ID,
                ASN_NUMBER,
                VENDOR_NAME,
                AdvancedShippingNoticeStatus.EXPECTED,
                PAST_DATE,
                null
        );
    }

    private AsnExtendedSummaryProjection givenAsnExtendedSummaryProjection() {
        return new AsnExtendedSummaryProjection(
                ASN_ID,
                ASN_NUMBER,
                VENDOR_NAME,
                AdvancedShippingNoticeStatus.ARRIVED,
                PAST_DATE,
                null,
                5L,
                3L,
                100L,
                60L
        );
    }

    private AsnDetailsProjection givenAsnDetailsProjection() {
        return new AsnDetailsProjection(
                List.of(new AsnUnitProjection(UNIT_ID, HandlingUnitType.DEFAULT, LPN, null)),
                List.of(new AsnContentProjection(LPN, SKU, QUANTITY))
        );
    }
}
