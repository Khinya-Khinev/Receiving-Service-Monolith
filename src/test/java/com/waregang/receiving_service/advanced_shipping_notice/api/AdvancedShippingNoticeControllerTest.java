package com.waregang.receiving_service.advanced_shipping_notice.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.AdvancedShippingNoticeController;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.*;
import com.waregang.receiving_service.advanced_shipping_notice.internal.application.AdvancedShippingNoticeMapper;
import com.waregang.receiving_service.advanced_shipping_notice.internal.application.AdvancedShippingNoticeService;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.common.internal.idempotency.IdempotencyInterceptor;
import com.waregang.receiving_service.common.internal.idempotency.WebMvcConfig;
import com.waregang.receiving_service.security.internal.configuration.JwtAuthenticationFilter;
import com.waregang.receiving_service.security.internal.configuration.SecurityConfiguration;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
                        JwtAuthenticationFilter.class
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
    private static final LocalDateTime FUTURE_DATE = LocalDateTime.of(2030, 1, 15, 10, 0);
    private static final LocalDateTime PAST_DATE = LocalDateTime.of(2020, 1, 1, 10, 0);
    private static final LocalDateTime PAST_TO_DATE = LocalDateTime.of(2020, 1, 10, 10, 0);

    @Autowired private MockMvcTester mockMvcTester;
    @Autowired private JsonMapper jsonMapper;

    @MockitoBean private AdvancedShippingNoticeService service;
    @MockitoBean private AdvancedShippingNoticeMapper mapper;

    @Test
    void createAsn_validRequest_returns201() {
        CreateAsnRequest request = givenValidCreateAsnRequest();
        CreateAsnResponse response = new CreateAsnResponse(ASN_ID);
        when(service.createAsn(any(CreateAsnRequest.class))).thenReturn(response);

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

        verifyNoInteractions(service);
    }

    @Test
    void getAsnsWithFilters_validParams_returns200() {
        AsnResponse asnResponse = givenAsnResponse();
        when(service.findAsnsWithFilters(any(Pageable.class), any(AsnFilters.class)))
                .thenReturn(new PageImpl<>(List.of(asnResponse)));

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

        verifyNoInteractions(service);
    }

    @Test
    void getAsnsWithFilters_invalidDateRange_returns400() {
        mockMvcTester.get()
                .uri(BASE_URL + "/search?from_date=" + PAST_TO_DATE + "&to_date=" + PAST_DATE)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(service);
    }

    @Test
    void getAsnsWithFilters_vendorNameExceedsMaxLength_returns400() {
        String longVendor = "V".repeat(51);

        mockMvcTester.get()
                .uri(BASE_URL + "/search?vendor=" + longVendor)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(service);
    }

    @Test
    void getAsn_existingId_returns200() {
        AdvancedShippingNoticeJpa asnEntity = mock(AdvancedShippingNoticeJpa.class);
        AsnResponse asnResponse = givenAsnResponse();
        when(service.findById(ASN_ID)).thenReturn(asnEntity);
        when(mapper.toAsnResponse(asnEntity)).thenReturn(asnResponse);

        var body = assertThat(mockMvcTester.get().uri(BASE_URL + "/{asn_id}", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.id").isEqualTo(ASN_ID.toString());
        body.extractingPath("$.asnNumber").isEqualTo(ASN_NUMBER);
        body.extractingPath("$.vendorName").isEqualTo(VENDOR_NAME);
    }

    @Test
    void getAsn_nonExistentId_returns404() {
        when(service.findById(NON_EXISTENT_ASN_ID))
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

        verifyNoInteractions(service);
    }

    @Test
    void getAsnDetails_existingId_returns200() {
        AsnDetailsResponse detailsResponse = givenAsnDetailsResponse();
        when(service.getAsnDetails(ASN_ID)).thenReturn(detailsResponse);

        var body = assertThat(mockMvcTester.get().uri(BASE_URL + "/{asn_id}/handling-units", ASN_ID))
                .hasStatus(HttpStatus.OK)
                .bodyJson();

        body.extractingPath("$.units[0].lpn").isEqualTo(LPN);
        body.extractingPath("$.contents[0].sku").isEqualTo(SKU);
        body.extractingPath("$.contents[0].quantity").isEqualTo(QUANTITY.intValue());
    }

    @Test
    void getAsnDetails_nonExistentId_returns404() {
        when(service.getAsnDetails(NON_EXISTENT_ASN_ID))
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

    private AsnResponse givenAsnResponse() {
        return new AsnResponse(
                ASN_ID,
                ASN_NUMBER,
                VENDOR_NAME,
                AdvancedShippingNoticeStatus.EXPECTED,
                PAST_DATE,
                null
        );
    }

    private AsnDetailsResponse givenAsnDetailsResponse() {
        return new AsnDetailsResponse(
                List.of(new CreateUnitRequest("DEFAULT", LPN, null)),
                List.of(new CreateContentRequest(LPN, SKU, QUANTITY))
        );
    }
}
