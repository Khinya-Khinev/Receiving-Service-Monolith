package com.waregang.receivingservice.receivingprocess.query.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.SkuQuantityDto;
import com.waregang.receivingservice.common.errorcode.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedTotalsDto;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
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

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoodsReceiptQueryServiceTest {

    private static final UUID RECEIPT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock
    private GoodsReceiptQueryRepository goodsReceiptQueryRepository;

    @InjectMocks
    private GoodsReceiptQueryService queryService;

    @Test
    void getReceiptDetails_existingReceipt_returnsUnitsAndContents() {
        List<ReceivedUnitDetailsProjection> units = List.of(
                new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-001", null),
                new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-002", "LPN-001")
        );
        List<ReceivedContentDetailsProjection> contents = List.of(
                new ReceivedContentDetailsProjection("LPN-002", "SKU-001", 10L)
        );
        when(goodsReceiptQueryRepository.existsById(RECEIPT_ID)).thenReturn(true);
        when(goodsReceiptQueryRepository.findUnitDetailsByReceiptId(RECEIPT_ID)).thenReturn(units);
        when(goodsReceiptQueryRepository.findContentDetailsByReceiptId(RECEIPT_ID)).thenReturn(contents);

        GoodsReceiptDetailsProjection result = queryService.getReceiptDetails(RECEIPT_ID);

        assertThat(result.units()).containsExactlyElementsOf(units);
        assertThat(result.contents()).containsExactlyElementsOf(contents);
    }

    @Test
    void getReceiptDetails_nonExistentReceipt_throwsAppException() {
        when(goodsReceiptQueryRepository.existsById(RECEIPT_ID)).thenReturn(false);

        assertThatThrownBy(() -> queryService.getReceiptDetails(RECEIPT_ID))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_NOT_FOUND);

        verify(goodsReceiptQueryRepository).existsById(RECEIPT_ID);
        verifyNoMoreInteractions(goodsReceiptQueryRepository);
    }

    @Test
    void findReceivedTotalsByAsnId_existingData_returnsUnitCountAndQuantitySum() {
        UUID asnId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.countReceivedUnitsByAsnId(asnId)).thenReturn(4L);
        when(goodsReceiptQueryRepository.sumReceivedQuantityByAsnId(asnId)).thenReturn(35L);

        ReceivedTotalsDto result = queryService.findReceivedTotalsByAsnId(asnId);

        assertThat(result).isEqualTo(new ReceivedTotalsDto(4L, 35L));
    }

    @Test
    void getReceivedUnits_withoutParentLpn_queriesUnfilteredPage() {
        Pageable pageable = PageRequest.of(0, 10);
        ReceivedUnitDetailsProjection unit = new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-001", null);
        when(goodsReceiptQueryRepository.existsById(RECEIPT_ID)).thenReturn(true);
        when(goodsReceiptQueryRepository.findUnitDetailsPageByReceiptId(RECEIPT_ID, pageable))
                .thenReturn(new PageImpl<>(List.of(unit)));

        Page<ReceivedUnitDetailsProjection> result = queryService.getReceivedUnits(RECEIPT_ID, null, pageable);

        assertThat(result.getContent()).containsExactly(unit);
        verify(goodsReceiptQueryRepository).findUnitDetailsPageByReceiptId(RECEIPT_ID, pageable);
    }

    @Test
    void getReceivedUnits_withParentLpn_queriesFilteredPage() {
        Pageable pageable = PageRequest.of(0, 10);
        ReceivedUnitDetailsProjection unit = new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-002", "LPN-001");
        when(goodsReceiptQueryRepository.existsById(RECEIPT_ID)).thenReturn(true);
        when(goodsReceiptQueryRepository.findUnitDetailsPageByReceiptIdAndParentLpn(RECEIPT_ID, "LPN-001", pageable))
                .thenReturn(new PageImpl<>(List.of(unit)));

        Page<ReceivedUnitDetailsProjection> result = queryService.getReceivedUnits(RECEIPT_ID, "LPN-001", pageable);

        assertThat(result.getContent()).containsExactly(unit);
        verify(goodsReceiptQueryRepository).findUnitDetailsPageByReceiptIdAndParentLpn(RECEIPT_ID, "LPN-001", pageable);
    }

    @Test
    void getReceivedUnitContents_existingUnit_returnsSkuQuantitiesInSingleQuery() {
        UUID unitId = UUID.randomUUID();
        List<SkuQuantityDto> expected = List.of(new SkuQuantityDto("SKU-001", 5L));
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId)).thenReturn(expected);

        List<SkuQuantityDto> result = queryService.getReceivedUnitContents(RECEIPT_ID, unitId);

        assertThat(result).containsExactlyElementsOf(expected);
        verify(goodsReceiptQueryRepository, never()).existsById(RECEIPT_ID);
        verify(goodsReceiptQueryRepository, never()).existsUnitByIdAndReceiptId(unitId, RECEIPT_ID);
    }

    @Test
    void getReceivedUnitContents_existingEmptyUnit_returnsEmptyList() {
        UUID unitId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId)).thenReturn(List.of());
        when(goodsReceiptQueryRepository.existsById(RECEIPT_ID)).thenReturn(true);
        when(goodsReceiptQueryRepository.existsUnitByIdAndReceiptId(unitId, RECEIPT_ID)).thenReturn(true);

        List<SkuQuantityDto> result = queryService.getReceivedUnitContents(RECEIPT_ID, unitId);

        assertThat(result).isEmpty();
    }

    @Test
    void getReceivedUnitContents_missingReceipt_throwsReceiptNotFound() {
        UUID unitId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId)).thenReturn(List.of());
        when(goodsReceiptQueryRepository.existsById(RECEIPT_ID)).thenReturn(false);

        assertThatThrownBy(() -> queryService.getReceivedUnitContents(RECEIPT_ID, unitId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIPT_NOT_FOUND);

        verify(goodsReceiptQueryRepository, never()).existsUnitByIdAndReceiptId(unitId, RECEIPT_ID);
    }

    @Test
    void getReceivedUnitContents_missingUnit_throwsReceivedUnitNotFound() {
        UUID unitId = UUID.randomUUID();
        when(goodsReceiptQueryRepository.findUnitContents(RECEIPT_ID, unitId)).thenReturn(List.of());
        when(goodsReceiptQueryRepository.existsById(RECEIPT_ID)).thenReturn(true);
        when(goodsReceiptQueryRepository.existsUnitByIdAndReceiptId(unitId, RECEIPT_ID)).thenReturn(false);

        assertThatThrownBy(() -> queryService.getReceivedUnitContents(RECEIPT_ID, unitId))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ReceivingErrorCode.RECEIVED_UNIT_NOT_FOUND);
    }
}
