package com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ReceivingErrorCode;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class GoodsReceiptQueryService {

    private static final String RECEIPT_ID = "receipt_id";

    private final GoodsReceiptQueryRepository goodsReceiptQueryRepository;

    @Transactional(readOnly = true)
    public Page<GoodsReceiptSummaryProjection> findGoodsReceipts(
            GoodsReceiptSearchCriteria criteria,
            Pageable pageable
    ) {
        return goodsReceiptQueryRepository.findProjectedAll(criteria, pageable);
    }

    @Transactional(readOnly = true)
    public GoodsReceiptDetailsProjection getReceiptDetails(UUID receiptId) {
        if (!goodsReceiptQueryRepository.existsById(receiptId)) {
            throw AppException.of(ReceivingErrorCode.RECEIPT_NOT_FOUND)
                    .with(RECEIPT_ID, receiptId);
        }

        List<ReceivedUnitDetailsProjection> units = goodsReceiptQueryRepository.findUnitDetailsByReceiptId(receiptId);
        List<ReceivedContentDetailsProjection> contents = goodsReceiptQueryRepository.findContentDetailsByReceiptId(receiptId);

        return new GoodsReceiptDetailsProjection(units, contents);
    }
}
