package com.waregang.receiving_service.advancedshippingnotice.query;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.query.AsnQueryRepository;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.query.AsnSearchQueryRepository;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.persistance.ContentRepositoryJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.persistance.HandlingUnitRepositoryJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnDetailsProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AsnQueryServiceTest {

    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 10L;

    @Mock private AsnQueryRepository asnQueryRepository;
    @Mock private AsnSearchQueryRepository asnSearchQueryRepository;
    @Mock private HandlingUnitRepositoryJpa huRepositoryJpa;
    @Mock private ContentRepositoryJpa contentRepositoryJpa;

    @InjectMocks private AsnQueryService queryService;

    @Test
    void getById_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findSummaryById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getById(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void getDetails_existingId_returnsDetailsProjection() {
        UUID asnId = UUID.randomUUID();
        AsnUnitProjection unit = new AsnUnitProjection(HandlingUnitType.PALLET, LPN, null);
        AsnContentProjection content = new AsnContentProjection(LPN, SKU, QUANTITY);
        when(asnQueryRepository.existsById(asnId)).thenReturn(true);
        when(asnQueryRepository.findUnitProjectionsByAsnId(asnId)).thenReturn(List.of(unit));
        when(asnQueryRepository.findContentProjectionsByAsnId(asnId)).thenReturn(List.of(content));

        AsnDetailsProjection result = queryService.getDetails(asnId);

        assertThat(result.units()).containsExactly(unit);
        assertThat(result.contents()).containsExactly(content);
    }

    @Test
    void getDetails_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.existsById(asnId)).thenReturn(false);

        assertThatThrownBy(() -> queryService.getDetails(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);

        verify(asnQueryRepository).existsById(asnId);
        verifyNoMoreInteractions(asnQueryRepository);
    }

    @Test
    void getAsnInfoById_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findAsnInfoById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getAsnInfoById(asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void validateScannedHuAgainstAsn_existingLpn_doesNotThrow() {
        UUID asnId = UUID.randomUUID();
        when(huRepositoryJpa.existsByLpnAndAsn_Id(LPN, asnId)).thenReturn(true);

        queryService.validateScannedHuAgainstAsn(LPN, asnId);

        verify(huRepositoryJpa).existsByLpnAndAsn_Id(LPN, asnId);
    }

    @Test
    void validateScannedHuAgainstAsn_nonExistentLpn_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(huRepositoryJpa.existsByLpnAndAsn_Id(LPN, asnId)).thenReturn(false);

        assertThatThrownBy(() -> queryService.validateScannedHuAgainstAsn(LPN, asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.LPN_NOT_IN_ASN);
    }

    @Test
    void validateScannedContentAgainstAsn_existingSku_doesNotThrow() {
        UUID asnId = UUID.randomUUID();
        when(contentRepositoryJpa.existsBySkuAndAsn_Id(SKU, asnId)).thenReturn(true);

        queryService.validateScannedContentAgainstAsn(SKU, asnId);

        verify(contentRepositoryJpa).existsBySkuAndAsn_Id(SKU, asnId);
    }

    @Test
    void validateScannedContentAgainstAsn_nonExistentSku_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(contentRepositoryJpa.existsBySkuAndAsn_Id(SKU, asnId)).thenReturn(false);

        assertThatThrownBy(() -> queryService.validateScannedContentAgainstAsn(SKU, asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN);
    }
}
