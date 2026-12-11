package com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.SkuQuantityDto;
import com.waregang.receivingservice.common.errorcode.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.ReceivingTotalsApi;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedTotalsDto;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class GoodsReceiptQueryService implements ReceivingTotalsApi {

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
        ensureReceiptExists(receiptId);

        List<ReceivedUnitDetailsProjection> units = goodsReceiptQueryRepository.findUnitDetailsByReceiptId(receiptId);
        List<ReceivedContentDetailsProjection> contents = goodsReceiptQueryRepository.findContentDetailsByReceiptId(receiptId);

        return new GoodsReceiptDetailsProjection(units, contents);
    }

    @Transactional(readOnly = true)
    public Page<ReceivedUnitDetailsProjection> getReceivedUnits(
            UUID receiptId,
            @Nullable String parentLpn,
            Pageable pageable
    ) {
        ensureReceiptExists(receiptId);

        if (parentLpn == null || parentLpn.isBlank()) {
            return goodsReceiptQueryRepository.findUnitDetailsPageByReceiptId(receiptId, pageable);
        }
        return goodsReceiptQueryRepository.findUnitDetailsPageByReceiptIdAndParentLpn(receiptId, parentLpn, pageable);
    }

    @Transactional(readOnly = true)
    public List<SkuQuantityDto> getReceivedUnitContents(UUID receiptId, UUID unitId) {
        List<SkuQuantityDto> contents = goodsReceiptQueryRepository.findUnitContents(receiptId, unitId);
        if (!contents.isEmpty()) {
            return contents;
        }

        ensureReceiptExists(receiptId);

        if (!goodsReceiptQueryRepository.existsUnitByIdAndReceiptId(unitId, receiptId)) {
            throw AppException.of(ReceivingErrorCode.RECEIVED_UNIT_NOT_FOUND)
                    .with(RECEIPT_ID, receiptId)
                    .with("unit_id", unitId);
        }

        return contents;
    }

    // TODO: Optimize received totals query (currently runs two separate aggregate queries per ASN summary).
    @Override
    @Transactional(readOnly = true)
    public ReceivedTotalsDto findReceivedTotalsByAsnId(UUID asnId) {
        long receivedHandlingUnits = goodsReceiptQueryRepository.countReceivedUnitsByAsnId(asnId);
        long receivedQty = goodsReceiptQueryRepository.sumReceivedQuantityByAsnId(asnId);
        return new ReceivedTotalsDto(receivedHandlingUnits, receivedQty);
    }

    private void ensureReceiptExists(UUID receiptId) {
        if (!goodsReceiptQueryRepository.existsById(receiptId)) {
            throw AppException.of(ReceivingErrorCode.RECEIPT_NOT_FOUND)
                    .with(RECEIPT_ID, receiptId);
        }
    }
}
