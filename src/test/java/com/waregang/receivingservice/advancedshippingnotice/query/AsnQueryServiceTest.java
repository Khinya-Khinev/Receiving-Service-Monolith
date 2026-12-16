package com.waregang.receivingservice.advancedshippingnotice.query;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.AsnQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.AsnSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.HandlingUnitSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.ContentRepositoryJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.HandlingUnitRepositoryJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnDetailsProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnExpectedSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnExtendedSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnUnitSearchCriteria;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.ReceivingTotalsApi;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedTotalsDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AsnQueryServiceTest {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String OTHER_WAREHOUSE_ID = "WH-999";
    private static final String LPN = "LPN-001";
    private static final String SKU = "SKU-001";
    private static final Long QUANTITY = 10L;

    @Mock private AsnQueryRepository asnQueryRepository;
    @Mock private AsnSearchQueryRepository asnSearchQueryRepository;
    @Mock private HandlingUnitSearchQueryRepository handlingUnitSearchQueryRepository;
    @Mock private HandlingUnitRepositoryJpa huRepositoryJpa;
    @Mock private ContentRepositoryJpa contentRepositoryJpa;
    @Mock private ReceivingTotalsApi receivingTotalsApi;

    @InjectMocks private AsnQueryService queryService;

    @Test
    void getById_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getById(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void getById_missingProjectionAfterWarehouseCheck_throwsAsnNotFound() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(asnQueryRepository.findSummaryById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getById(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);
    }

    @Test
    void getById_differentWarehouse_throwsWarehouseMismatch() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getById(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.WAREHOUSE_MISMATCH);
    }

    @Test
    void getSummaryById_existingAsn_returnsExtendedSummaryWithReceivedTotals() {
        UUID asnId = UUID.randomUUID();
        Instant expectedArrival = Instant.parse("2030-01-15T10:00:00Z");
        AsnExpectedSummaryProjection expected = new AsnExpectedSummaryProjection(
                asnId, "ASN-001", "Acme", AdvancedShippingNoticeStatus.ARRIVED, expectedArrival, null, 5L, 100L
        );
        ReceivedTotalsDto received = new ReceivedTotalsDto(3L, 60L);
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(asnQueryRepository.findExpectedSummaryById(asnId)).thenReturn(Optional.of(expected));
        when(receivingTotalsApi.findReceivedTotalsByAsnId(asnId)).thenReturn(received);

        AsnExtendedSummaryProjection result = queryService.getSummaryById(asnId, WAREHOUSE_ID);

        assertThat(result.id()).isEqualTo(asnId);
        assertThat(result.totalHandlingUnits()).isEqualTo(5L);
        assertThat(result.receivedHandlingUnits()).isEqualTo(3L);
        assertThat(result.totalQty()).isEqualTo(100L);
        assertThat(result.receivedQty()).isEqualTo(60L);
    }

    @Test
    void getSummaryById_nonExistentAsn_throwsAppExceptionAndNeverCallsReceivingApi() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getSummaryById(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);

        verifyNoInteractions(receivingTotalsApi);
    }

    @Test
    void getSummaryById_missingExpectedProjection_throwsAsnNotFound() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(asnQueryRepository.findExpectedSummaryById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getSummaryById(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);

        verifyNoInteractions(receivingTotalsApi);
    }

    @Test
    void getSummaryById_differentWarehouse_throwsWarehouseMismatchAndNeverCallsReceivingApi() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getSummaryById(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.WAREHOUSE_MISMATCH);

        verifyNoInteractions(receivingTotalsApi);
    }

    @Test
    void getDetails_existingId_returnsAsnDetailsProjection() {
        UUID asnId = UUID.randomUUID();
        AsnUnitProjection unit = new AsnUnitProjection(UUID.randomUUID(), HandlingUnitType.PALLET, LPN, null);
        AsnContentProjection content = new AsnContentProjection(LPN, SKU, QUANTITY);
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(asnQueryRepository.findUnitProjectionsByAsnId(asnId)).thenReturn(List.of(unit));
        when(asnQueryRepository.findContentProjectionsByAsnId(asnId)).thenReturn(List.of(content));

        AsnDetailsProjection result = queryService.getAsnDetails(asnId, WAREHOUSE_ID);

        assertThat(result.units()).containsExactly(unit);
        assertThat(result.contents()).containsExactly(content);
    }

    @Test
    void searchCursor_validParams_delegatesToRepository() {
        AsnSearchCriteria criteria = new AsnSearchCriteria(null, null, AdvancedShippingNoticeStatus.EXPECTED, "Acme", WAREHOUSE_ID);
        Sort sort = Sort.by(Sort.Order.desc("arrivalTimeline.expected"));
        AsnSummaryProjection summary = new AsnSummaryProjection(
                UUID.randomUUID(), "ASN-001", "Acme", AdvancedShippingNoticeStatus.EXPECTED, Instant.now(), null
        );
        CursorPageResponse<AsnSummaryProjection> expectedPage = new CursorPageResponse<>(List.of(summary), "cur-1", true, 10);
        when(asnSearchQueryRepository.searchSummariesCursor(criteria, sort, 10, null)).thenReturn(expectedPage);

        CursorPageResponse<AsnSummaryProjection> result = queryService.searchCursor(criteria, sort, 10, null);

        assertThat(result).isSameAs(expectedPage);
        verify(asnSearchQueryRepository).searchSummariesCursor(criteria, sort, 10, null);
    }

    @Test
    void getHandlingUnits_existingAsn_returnsCursorPagedUnits() {
        UUID asnId = UUID.randomUUID();
        AsnUnitSearchCriteria criteria = new AsnUnitSearchCriteria(HandlingUnitType.PALLET, null);
        Sort sort = Sort.by(Sort.Order.asc("lpn"));
        AsnUnitProjection unit = new AsnUnitProjection(UUID.randomUUID(), HandlingUnitType.PALLET, LPN, null);
        CursorPageResponse<AsnUnitProjection> expectedPage = new CursorPageResponse<>(List.of(unit), null, false, 10);

        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(handlingUnitSearchQueryRepository.searchUnitsCursor(asnId, criteria, sort, 10, null)).thenReturn(expectedPage);

        CursorPageResponse<AsnUnitProjection> result =
                queryService.getHandlingUnits(asnId, criteria, sort, 10, null, WAREHOUSE_ID);

        assertThat(result.content()).containsExactly(unit);
        verify(handlingUnitSearchQueryRepository).searchUnitsCursor(asnId, criteria, sort, 10, null);
    }

    @Test
    void getHandlingUnits_nonExistentAsn_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        AsnUnitSearchCriteria criteria = new AsnUnitSearchCriteria(null, null);
        Sort unsorted = Sort.unsorted();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getHandlingUnits(asnId, criteria, unsorted, 10, null, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);

        verifyNoInteractions(handlingUnitSearchQueryRepository);
    }

    @Test
    void getHandlingUnits_differentWarehouse_throwsWarehouseMismatch() {
        UUID asnId = UUID.randomUUID();
        AsnUnitSearchCriteria criteria = new AsnUnitSearchCriteria(null, null);
        Sort unsorted = Sort.unsorted();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getHandlingUnits(asnId, criteria, unsorted, 10, null, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.WAREHOUSE_MISMATCH);

        verifyNoInteractions(handlingUnitSearchQueryRepository);
    }

    @Test
    void getHandlingUnitContents_existingUnit_returnsSkuQuantitiesInSingleQuery() {
        UUID asnId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        List<SkuQuantityDto> expected = List.of(new SkuQuantityDto(SKU, QUANTITY));

        when(asnQueryRepository.findUnitContents(asnId, unitId, WAREHOUSE_ID)).thenReturn(expected);

        List<SkuQuantityDto> result = queryService.getHandlingUnitContents(asnId, unitId, WAREHOUSE_ID);

        assertThat(result).containsExactlyElementsOf(expected);
        verify(asnQueryRepository, never()).findWarehouseIdById(asnId);
        verifyNoInteractions(huRepositoryJpa);
    }

    @Test
    void getHandlingUnitContents_existingEmptyUnit_returnsEmptyList() {
        UUID asnId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();

        when(asnQueryRepository.findUnitContents(asnId, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(huRepositoryJpa.existsByIdAndAsn_Id(unitId, asnId)).thenReturn(true);

        List<SkuQuantityDto> result = queryService.getHandlingUnitContents(asnId, unitId, WAREHOUSE_ID);

        assertThat(result).isEmpty();
    }

    @Test
    void getHandlingUnitContents_nonExistentAsn_throwsAsnNotFound() {
        UUID asnId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        when(asnQueryRepository.findUnitContents(asnId, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getHandlingUnitContents(asnId, unitId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);

        verifyNoInteractions(huRepositoryJpa);
    }

    @Test
    void getHandlingUnitContents_differentWarehouse_throwsWarehouseMismatch() {
        UUID asnId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        when(asnQueryRepository.findUnitContents(asnId, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getHandlingUnitContents(asnId, unitId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.WAREHOUSE_MISMATCH);

        verifyNoInteractions(huRepositoryJpa);
    }

    @Test
    void getHandlingUnitContents_nonExistentUnitInAsn_throwsHandlingUnitNotFound() {
        UUID asnId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        when(asnQueryRepository.findUnitContents(asnId, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(huRepositoryJpa.existsByIdAndAsn_Id(unitId, asnId)).thenReturn(false);

        assertThatThrownBy(() -> queryService.getHandlingUnitContents(asnId, unitId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.HANDLING_UNIT_NOT_FOUND);
    }

    @Test
    void getAsnDetails_nonExistentId_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getAsnDetails(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.ASN_NOT_FOUND);

        verify(asnQueryRepository).findWarehouseIdById(asnId);
        verifyNoMoreInteractions(asnQueryRepository);
    }

    @Test
    void getAsnDetails_differentWarehouse_throwsWarehouseMismatch() {
        UUID asnId = UUID.randomUUID();
        when(asnQueryRepository.findWarehouseIdById(asnId)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getAsnDetails(asnId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.WAREHOUSE_MISMATCH);

        verify(asnQueryRepository).findWarehouseIdById(asnId);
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
    void validateLpnAgainstAsn_existingLpn_doesNotThrow() {
        UUID asnId = UUID.randomUUID();
        when(huRepositoryJpa.existsByLpnAndAsn_Id(LPN, asnId)).thenReturn(true);

        queryService.validateLpnAgainstAsn(LPN, asnId);

        verify(huRepositoryJpa).existsByLpnAndAsn_Id(LPN, asnId);
    }

    @Test
    void validateLpnAgainstAsn_nonExistentLpn_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(huRepositoryJpa.existsByLpnAndAsn_Id(LPN, asnId)).thenReturn(false);

        assertThatThrownBy(() -> queryService.validateLpnAgainstAsn(LPN, asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.LPN_NOT_IN_ASN);
    }

    @Test
    void validateSkuAgainstAsn_existingSku_doesNotThrow() {
        UUID asnId = UUID.randomUUID();
        when(contentRepositoryJpa.existsBySkuAndAsn_Id(SKU, asnId)).thenReturn(true);

        queryService.validateSkuAgainstAsn(SKU, asnId);

        verify(contentRepositoryJpa).existsBySkuAndAsn_Id(SKU, asnId);
    }

    @Test
    void validateSkuAgainstAsn_nonExistentSku_throwsAppException() {
        UUID asnId = UUID.randomUUID();
        when(contentRepositoryJpa.existsBySkuAndAsn_Id(SKU, asnId)).thenReturn(false);

        assertThatThrownBy(() -> queryService.validateSkuAgainstAsn(SKU, asnId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AsnErrorCode.SKU_NOT_IN_ASN);
    }
}
