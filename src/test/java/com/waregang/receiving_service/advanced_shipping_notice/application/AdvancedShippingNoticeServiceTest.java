package com.waregang.receiving_service.advanced_shipping_notice.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.*;
import com.waregang.receiving_service.advanced_shipping_notice.internal.application.AdvancedShippingNoticeMapper;
import com.waregang.receiving_service.advanced_shipping_notice.internal.application.AdvancedShippingNoticeService;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.advanced_shipping_notice.internal.infrastructure.jpa_repositories.AdvancedShippingNoticeRepositoryJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.infrastructure.jpa_repositories.ContentRepositoryJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.infrastructure.jpa_repositories.HandlingUnitRepositoryJpa;
import com.waregang.receiving_service.receiving_process.AsnInfo;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.test_utils.mothers.AdvancedShippingNoticeJpaMother;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdvancedShippingNoticeServiceTest {

    private static final String VALID_WH = "WH-001";
    private static final String ASN_NUMBER = "ASN-001";
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 10L;

    @Mock private AdvancedShippingNoticeRepositoryJpa asnRepository;
    @Mock private HandlingUnitRepositoryJpa huRepositoryJpa;
    @Mock private ContentRepositoryJpa contentRepositoryJpa;
    @Mock private AdvancedShippingNoticeMapper mapper;

    @InjectMocks private AdvancedShippingNoticeService asnService;

    @Test
    void createAsn_validRequest_savesAndReturnsResponse() {
        CreateAsnRequest request = givenCreateAsnRequest();
        AdvancedShippingNoticeJpa entity = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        when(mapper.toEntity(request)).thenReturn(entity);
        when(asnRepository.save(entity)).thenReturn(entity);

        CreateAsnResponse response = asnService.createAsn(request);

        assertThat(response.asnId()).isEqualTo(entity.getId());
        verify(asnRepository).save(entity);
    }

    @Test
    void getAsnDetails_existingId_returnsDetailsResponse() {
        UUID asnId = UUID.randomUUID();
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.asnWithPalletAndContent(VALID_WH, LPN, SKU, QUANTITY);
        when(asnRepository.findByIdWithHandlingUnits(asnId)).thenReturn(Optional.of(asn));

        AsnDetailsResponse response = asnService.getAsnDetails(asnId);

        assertThat(response.units()).hasSize(1);
        assertThat(response.units().getFirst().lpn()).isEqualTo(LPN);
        assertThat(response.contents()).hasSize(1);
        assertThat(response.contents().getFirst().sku()).isEqualTo(SKU);
        assertThat(response.contents().getFirst().quantity()).isEqualTo(QUANTITY);
    }

    @Test
    void getAsnDetails_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnRepository.findByIdWithHandlingUnits(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> asnService.getAsnDetails(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void findById_existingId_returnsAsn() {
        UUID asnId = UUID.randomUUID();
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        when(asnRepository.findById(asnId)).thenReturn(Optional.of(asn));

        AdvancedShippingNoticeJpa result = asnService.findById(asnId);

        assertThat(result).isSameAs(asn);
    }

    @Test
    void findById_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnRepository.findById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> asnService.findById(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void findAsnsWithFilters_validFilters_returnsPageOfAsnResponse() {
        Pageable pageable = PageRequest.of(0, 10);
        AsnFilters filters = new AsnFilters(null, null, AdvancedShippingNoticeStatus.EXPECTED, null);
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        AsnResponse asnResponse = new AsnResponse(asn.getId(), asn.getAsnNumber(), asn.getVendorName(),
                asn.getStatus(), asn.getArrivalTimeline().getExpected(), null);

        when(asnRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(asn)));
        when(mapper.toAsnResponse(asn)).thenReturn(asnResponse);

        Page<AsnResponse> result = asnService.findAsnsWithFilters(pageable, filters);

        assertThat(result.getContent()).containsExactly(asnResponse);
    }

    @Test
    void findAndMarkAsArrived_matchingWarehouse_marksArrivedAndReturnsInfo() {
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        when(asnRepository.findByAsnNumber(ASN_NUMBER)).thenReturn(Optional.of(asn));

        AsnInfo info = asnService.findAndMarkAsArrived(ASN_NUMBER, VALID_WH);

        assertThat(info.id()).isEqualTo(asn.getId());
        assertThat(info.asnNumber()).isEqualTo(asn.getAsnNumber());
        assertThat(info.warehouseId()).isEqualTo(VALID_WH);
        assertThat(asn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.ARRIVED);
    }

    @Test
    void findAndMarkAsArrived_nonExistentAsnNumber_throwsAppException() {
        when(asnRepository.findByAsnNumber(ASN_NUMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> asnService.findAndMarkAsArrived(ASN_NUMBER, VALID_WH))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void getAsnInfoById_existingId_returnsAsnInfo() {
        UUID asnId = UUID.randomUUID();
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.expectedAsn(VALID_WH);
        when(asnRepository.findById(asnId)).thenReturn(Optional.of(asn));

        AsnInfo info = asnService.getAsnInfoById(asnId);

        assertThat(info.id()).isEqualTo(asn.getId());
        assertThat(info.asnNumber()).isEqualTo(asn.getAsnNumber());
        assertThat(info.warehouseId()).isEqualTo(VALID_WH);
    }

    @Test
    void getAsnInfoById_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnRepository.findById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> asnService.getAsnInfoById(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void validateScannedHuAgainstAsn_existingLpn_doesNotThrow() {
        UUID asnId = UUID.randomUUID();
        when(huRepositoryJpa.existsByLpnAndAsn_Id(LPN, asnId)).thenReturn(true);

        asnService.validateScannedHuAgainstAsn(LPN, asnId);

        verify(huRepositoryJpa).existsByLpnAndAsn_Id(LPN, asnId);
    }

    @Test
    void validateScannedHuAgainstAsn_nonExistentLpn_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(huRepositoryJpa.existsByLpnAndAsn_Id(LPN, asnId)).thenReturn(false);

        assertThatThrownBy(() -> asnService.validateScannedHuAgainstAsn(LPN, asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.LPN_NOT_IN_ASN);
    }

    @Test
    void validateScannedContentAgainstAsn_existingSku_doesNotThrow() {
        UUID asnId = UUID.randomUUID();
        when(contentRepositoryJpa.existsBySkuAndAsn_Id(SKU, asnId)).thenReturn(true);

        asnService.validateScannedContentAgainstAsn(SKU, asnId);

        verify(contentRepositoryJpa).existsBySkuAndAsn_Id(SKU, asnId);
    }

    @Test
    void validateScannedContentAgainstAsn_nonExistentSku_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(contentRepositoryJpa.existsBySkuAndAsn_Id(SKU, asnId)).thenReturn(false);

        assertThatThrownBy(() -> asnService.validateScannedContentAgainstAsn(SKU, asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN);
    }

    @Test
    void closeAsn_existingArrivedAsn_closesAsn() {
        UUID asnId = UUID.randomUUID();
        AdvancedShippingNoticeJpa asn = AdvancedShippingNoticeJpaMother.arrivedAsn(VALID_WH);
        when(asnRepository.findById(asnId)).thenReturn(Optional.of(asn));

        asnService.closeAsn(asnId);

        assertThat(asn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.CLOSED);
    }

    @Test
    void closeAsn_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnRepository.findById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> asnService.closeAsn(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    private CreateAsnRequest givenCreateAsnRequest() {
        return new CreateAsnRequest(
                "EXT-001",
                ASN_NUMBER,
                VALID_WH,
                "Vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("DEFAULT", LPN, null)),
                List.of(new CreateContentRequest(LPN, SKU, QUANTITY))
        );
    }
}
