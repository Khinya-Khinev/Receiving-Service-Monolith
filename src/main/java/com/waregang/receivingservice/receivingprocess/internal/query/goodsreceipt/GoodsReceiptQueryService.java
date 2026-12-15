package com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.LikePatternUtils;
import com.waregang.receivingservice.common.PaginationUtils;
import com.waregang.receivingservice.common.SkuQuantityDto;
import com.waregang.receivingservice.common.errorcode.ReceivingErrorCode;
import com.waregang.receivingservice.receivingprocess.ReceivingTotalsApi;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedTotalsDto;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptSearchQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedContentDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedTotalsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class GoodsReceiptQueryService implements ReceivingTotalsApi {

    private static final String RECEIPT_ID = "receipt_id";
    private static final Sort DEFAULT_UNIT_SORT = Sort.by(
            Sort.Order.asc("lpn"),
            Sort.Order.asc(PaginationUtils.ID_PROPERTY)
    );

    private final GoodsReceiptQueryRepository goodsReceiptQueryRepository;
    private final GoodsReceiptSearchQueryRepository goodsReceiptSearchQueryRepository;

    @Transactional(readOnly = true)
    public Page<GoodsReceiptSummaryProjection> findGoodsReceipts(
            GoodsReceiptSearchCriteria criteria,
            Pageable pageable
    ) {
        return goodsReceiptSearchQueryRepository.searchSummaries(criteria, pageable);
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
        Pageable effectivePageable = PaginationUtils.withDeterministicSort(pageable, DEFAULT_UNIT_SORT);

        if (parentLpn == null || parentLpn.isBlank()) {
            return goodsReceiptQueryRepository.findUnitDetailsPageByReceiptId(receiptId, effectivePageable);
        }
        String parentLpnPrefix = LikePatternUtils.toLowerPrefixPattern(parentLpn);
        return goodsReceiptQueryRepository.findUnitDetailsPageByReceiptIdAndParentLpn(
                receiptId,
                parentLpnPrefix,
                effectivePageable
        );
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

    @Override
    @Transactional(readOnly = true)
    public ReceivedTotalsDto findReceivedTotalsByAsnId(UUID asnId) {
        ReceivedTotalsProjection totals = goodsReceiptQueryRepository.findReceivedTotalsByAsnId(asnId);
        return new ReceivedTotalsDto(totals.receivedHandlingUnits(), totals.receivedQty());
    }

    private void ensureReceiptExists(UUID receiptId) {
        if (!goodsReceiptQueryRepository.existsById(receiptId)) {
            throw AppException.of(ReceivingErrorCode.RECEIPT_NOT_FOUND)
                    .with(RECEIPT_ID, receiptId);
        }
    }
}
