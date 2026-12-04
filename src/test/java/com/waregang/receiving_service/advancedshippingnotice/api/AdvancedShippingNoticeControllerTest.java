package com.waregang.receiving_service.advancedshippingnotice.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.AdvancedShippingNoticeController;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.dto.CreateAsnCommand;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnDetailsProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.common.internal.idempotency.IdempotencyInterceptor;
import com.waregang.receiving_service.common.internal.idempotency.WebMvcConfig;
import com.waregang.receiving_service.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receiving_service.security.configuration.SecurityConfiguration;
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
    private static final UUID ASN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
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

    @Test
    void createAsn_validRequest_returns201() {
        CreateAsnRequest request = givenValidCreateAsnRequest();
        when(commandService.createAsn(any(CreateAsnCommand.class))).thenReturn(ASN_ID);

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(request))
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.asnId").isEqualTo(ASN_ID.toString());
    }

    @Test
    void createAsn_invalidRequest_returns400() {
        CreateAsnRequest invalidRequest = givenInvalidCreateAsnRequest();

        mockMvcTester.post().with(csrf())
                .uri(BASE_URL)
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
                .uri(BASE_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(cyclicRequest))
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(commandService, queryService);
    }

    @Test
    void getAsnsWithFilters_futureFromDate_returns400() {
        mockMvcTester.get()
                .uri(BASE_URL + "/search?from_date=" + FUTURE_DATE)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsnsWithFilters_equalFromAndToDate_returns200() {
        when(queryService.search(any(Pageable.class), any(AsnSearchCriteria.class)))
                .thenReturn(new PageImpl<>(List.of(givenAsnSummaryProjection())));

        mockMvcTester.get()
                .uri(BASE_URL + "/search?from_date=" + PAST_DATE + "&to_date=" + PAST_DATE)
                .assertThat()
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void getAsnsWithFilters_validParams_returns200() {
        AsnSummaryProjection projection = givenAsnSummaryProjection();
        when(queryService.search(any(Pageable.class), any(AsnSearchCriteria.class)))
                .thenReturn(new PageImpl<>(List.of(projection)));

        var body = mockMvcTester.get()
                .uri(BASE_URL + "/search?page=0&size=10&from_date=" + PAST_DATE + "&to_date=" + PAST_TO_DATE + "&status=EXPECTED&vendor=" + VENDOR_NAME)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.content[0].id").isEqualTo(ASN_ID.toString());
        body.extractingPath("$.content[0].asnNumber").isEqualTo(ASN_NUMBER);
    }

    @Test
    void getAsnsWithFilters_invalidSortProperty_returns400() {
        mockMvcTester.get()
                .uri(BASE_URL + "/search?sort=forbiddenProperty,asc")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsnsWithFilters_invalidDateRange_returns400() {
        mockMvcTester.get()
                .uri(BASE_URL + "/search?from_date=" + PAST_TO_DATE + "&to_date=" + PAST_DATE)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsnsWithFilters_vendorNameExceedsMaxLength_returns400() {
        String longVendor = "V".repeat(51);

        mockMvcTester.get()
                .uri(BASE_URL + "/search?vendor=" + longVendor)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsn_existingId_returns200() {
        AsnSummaryProjection projection = givenAsnSummaryProjection();
        when(queryService.getById(ASN_ID)).thenReturn(projection);

        var body = assertThat(mockMvcTester.get().uri(BASE_URL + "/{asn_id}", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.id").isEqualTo(ASN_ID.toString());
        body.extractingPath("$.asnNumber").isEqualTo(ASN_NUMBER);
        body.extractingPath("$.vendorName").isEqualTo(VENDOR_NAME);
    }

    @Test
    void getAsn_nonExistentId_returns404() {
        when(queryService.getById(NON_EXISTENT_ASN_ID))
                .thenThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND).with("asn_id", NON_EXISTENT_ASN_ID));

        mockMvcTester.get().uri(BASE_URL + "/{asn_id}", NON_EXISTENT_ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void getAsn_invalidUuid_returns400() {
        mockMvcTester.get().uri(BASE_URL + "/invalid-uuid")
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(queryService);
    }

    @Test
    void getAsnDetails_existingId_returns200() {
        AsnDetailsProjection detailsProjection = givenAsnDetailsProjection();
        when(queryService.getDetails(ASN_ID)).thenReturn(detailsProjection);

        var body = assertThat(mockMvcTester.get().uri(BASE_URL + "/{asn_id}/handling-units", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.units[0].type").isEqualTo("DEFAULT");
        body.extractingPath("$.units[0].lpn").isEqualTo(LPN);
        body.extractingPath("$.contents[0].parentLpn").isEqualTo(LPN);
        body.extractingPath("$.contents[0].sku").isEqualTo(SKU);
        body.extractingPath("$.contents[0].quantity").isEqualTo(QUANTITY.intValue());
    }

    @Test
    void getAsnDetails_nonExistentId_returns404() {
        when(queryService.getDetails(NON_EXISTENT_ASN_ID))
                .thenThrow(AppException.of(AsnErrorCode.ASN_NOT_FOUND).with("asn_id", NON_EXISTENT_ASN_ID));

        mockMvcTester.get().uri(BASE_URL + "/{asn_id}/handling-units", NON_EXISTENT_ASN_ID)
                .assertThat()
                .hasStatus(HttpStatus.NOT_FOUND);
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

    private AsnDetailsProjection givenAsnDetailsProjection() {
        return new AsnDetailsProjection(
                List.of(new AsnUnitProjection(HandlingUnitType.DEFAULT, LPN, null)),
                List.of(new AsnContentProjection(LPN, SKU, QUANTITY))
        );
    }
}
