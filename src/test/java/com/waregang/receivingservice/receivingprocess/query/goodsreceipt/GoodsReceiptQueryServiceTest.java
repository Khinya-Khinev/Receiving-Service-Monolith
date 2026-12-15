package com.waregang.receivingservice.receivingprocess.query.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedTotalsDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptSearchQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedTotalsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoodsReceiptQueryServiceTest {

    private static final UUID RECEIPT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String WAREHOUSE_ID = "WH-001";
    private static final String OTHER_WAREHOUSE_ID = "WH-999";

    @Mock
    private GoodsReceiptQueryRepository goodsReceiptQueryRepository;

    @Mock
    private GoodsReceiptSearchQueryRepository goodsReceiptSearchQueryRepository;

    @InjectMocks
    private GoodsReceiptQueryService queryService;

    @Test
    void findGoodsReceipts_withCriteriaAndPageable_delegatesToSearchQueryRepository() {
        GoodsReceiptSearchCriteria criteria = new GoodsReceiptSearchCriteria("WH-001", GoodsReceiptStatus.OPEN);
        Pageable pageable = PageRequest.of(0, 10);
        GoodsReceiptSummaryProjection summary = new GoodsReceiptSummaryProjection(
                RECEIPT_ID, GoodsReceiptStatus.OPEN, "WH-001", "GATE-1", UUID.randomUUID(), null, UUID.randomUUID()
        );
        Page<GoodsReceiptSummaryProjection> expected = new PageImpl<>(List.of(summary), pageable, 1);
        when(goodsReceiptSearchQueryRepository.searchSummaries(criteria, pageable)).thenReturn(expected);

        Page<GoodsReceiptSummaryProjection> result = queryService.findGoodsReceipts(criteria, pageable);

        assertThat(result).isSameAs(expected);
        verify(goodsReceiptSearchQueryRepository).searchSummaries(criteria, pageable);
    }

    @Test
    void getReceiptDetails_existingReceipt_returnsUnitsAndContents() {
        List<ReceivedUnitDetailsProjection> units = List.of(
                new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-001", null),
                new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-002", "LPN-001")
        );
        List<ReceivedContentDetailsProjection> contents = List.of(
                new ReceivedContentDetailsProjection("LPN-002", "SKU-001", 10L)
        );
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(goodsReceiptQueryRepository.findUnitDetailsByReceiptId(RECEIPT_ID)).thenReturn(units);
        when(goodsReceiptQueryRepository.findContentDetailsByReceiptId(RECEIPT_ID)).thenReturn(contents);

        GoodsReceiptDetailsProjection result = queryService.getReceiptDetails(RECEIPT_ID, WAREHOUSE_ID);

        assertThat(result.units()).containsExactlyElementsOf(units);
        assertThat(result.contents()).containsExactlyElementsOf(contents);
    }

    @Test
    void getReceiptDetails_nonExistentReceipt_throwsAppException() {
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getReceiptDetails(RECEIPT_ID, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_NOT_FOUND);

        verify(goodsReceiptQueryRepository).findWarehouseIdById(RECEIPT_ID);
        verifyNoMoreInteractions(goodsReceiptQueryRepository);
    }

    @Test
    void getReceiptDetails_differentWarehouse_throwsWarehouseMismatch() {
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getReceiptDetails(RECEIPT_ID, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WAREHOUSE_MISMATCH);

        verify(goodsReceiptQueryRepository).findWarehouseIdById(RECEIPT_ID);
        verifyNoMoreInteractions(goodsReceiptQueryRepository);
    }

    @Test
    void findReceivedTotalsByAsnId_existingData_returnsUnitCountAndQuantitySum() {
        UUID asnId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findReceivedTotalsByAsnId(asnId))
                .thenReturn(new ReceivedTotalsProjection(4L, 35L));

        ReceivedTotalsDto result = queryService.findReceivedTotalsByAsnId(asnId);

        assertThat(result).isEqualTo(new ReceivedTotalsDto(4L, 35L));
    }

    @Test
    void getReceivedUnits_withoutParentLpn_queriesUnfilteredPageWithDeterministicSort() {
        Pageable pageable = PageRequest.of(0, 10);
        Pageable expectedPageable = PageRequest.of(0, 10, Sort.by(Sort.Order.asc("lpn"), Sort.Order.asc("id")));
        ReceivedUnitDetailsProjection unit = new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-001", null);
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(goodsReceiptQueryRepository.findUnitDetailsPageByReceiptId(RECEIPT_ID, expectedPageable))
                .thenReturn(new PageImpl<>(List.of(unit)));

        Page<ReceivedUnitDetailsProjection> result = queryService.getReceivedUnits(RECEIPT_ID, null, pageable, WAREHOUSE_ID);

        assertThat(result.getContent()).containsExactly(unit);
        verify(goodsReceiptQueryRepository).findUnitDetailsPageByReceiptId(RECEIPT_ID, expectedPageable);
    }

    @Test
    void getReceivedUnits_withParentLpn_queriesFilteredPageWithLowerPrefixAndDeterministicSort() {
        Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Order.desc("lpn")));
        Pageable expectedPageable = PageRequest.of(0, 10, Sort.by(Sort.Order.desc("lpn"), Sort.Order.asc("id")));
        ReceivedUnitDetailsProjection unit = new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-002", "LPN-001");
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(goodsReceiptQueryRepository.findUnitDetailsPageByReceiptIdAndParentLpn(
                RECEIPT_ID, "lpn-001%", expectedPageable))
                .thenReturn(new PageImpl<>(List.of(unit)));

        Page<ReceivedUnitDetailsProjection> result = queryService.getReceivedUnits(RECEIPT_ID, "LPN-001", pageable, WAREHOUSE_ID);

        assertThat(result.getContent()).containsExactly(unit);
        verify(goodsReceiptQueryRepository).findUnitDetailsPageByReceiptIdAndParentLpn(
                RECEIPT_ID, "lpn-001%", expectedPageable);
    }

    @Test
    void getReceivedUnits_differentWarehouse_throwsWarehouseMismatch() {
        Pageable pageable = PageRequest.of(0, 10);
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getReceivedUnits(RECEIPT_ID, null, pageable, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WAREHOUSE_MISMATCH);

        verifyNoMoreInteractions(goodsReceiptQueryRepository);
    }

    @Test
    void getReceivedUnitContents_existingUnit_returnsSkuQuantitiesInSingleQuery() {
        UUID unitId = UUID.randomUUID();
        List<SkuQuantityDto> expected = List.of(new SkuQuantityDto("SKU-001", 5L));
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID)).thenReturn(expected);

        List<SkuQuantityDto> result = queryService.getReceivedUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID);

        assertThat(result).containsExactlyElementsOf(expected);
        verify(goodsReceiptQueryRepository, never()).findWarehouseIdById(RECEIPT_ID);
        verify(goodsReceiptQueryRepository, never()).existsUnitByIdAndReceiptId(unitId, RECEIPT_ID);
    }

    @Test
    void getReceivedUnitContents_existingEmptyUnit_returnsEmptyList() {
        UUID unitId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(goodsReceiptQueryRepository.existsUnitByIdAndReceiptId(unitId, RECEIPT_ID)).thenReturn(true);

        List<SkuQuantityDto> result = queryService.getReceivedUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID);

        assertThat(result).isEmpty();
    }

    @Test
    void getReceivedUnitContents_missingReceipt_throwsReceiptNotFound() {
        UUID unitId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.getReceivedUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_NOT_FOUND);

        verify(goodsReceiptQueryRepository, never()).existsUnitByIdAndReceiptId(unitId, RECEIPT_ID);
    }

    @Test
    void getReceivedUnitContents_differentWarehouse_throwsWarehouseMismatch() {
        UUID unitId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(OTHER_WAREHOUSE_ID));

        assertThatThrownBy(() -> queryService.getReceivedUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.WAREHOUSE_MISMATCH);

        verify(goodsReceiptQueryRepository, never()).existsUnitByIdAndReceiptId(unitId, RECEIPT_ID);
    }

    @Test
    void getReceivedUnitContents_missingUnit_throwsReceivedUnitNotFound() {
        UUID unitId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID)).thenReturn(List.of());
        when(goodsReceiptQueryRepository.findWarehouseIdById(RECEIPT_ID)).thenReturn(Optional.of(WAREHOUSE_ID));
        when(goodsReceiptQueryRepository.existsUnitByIdAndReceiptId(unitId, RECEIPT_ID)).thenReturn(false);

        assertThatThrownBy(() -> queryService.getReceivedUnitContents(RECEIPT_ID, unitId, WAREHOUSE_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIVED_UNIT_NOT_FOUND);
    }
}
