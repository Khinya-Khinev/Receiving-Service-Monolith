package com.waregang.receiving_service.receivingprocess.query.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
                new ReceivedUnitDetailsProjection("DEFAULT", "LPN-001", null),
                new ReceivedUnitDetailsProjection("DEFAULT", "LPN-002", "LPN-001")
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
}
