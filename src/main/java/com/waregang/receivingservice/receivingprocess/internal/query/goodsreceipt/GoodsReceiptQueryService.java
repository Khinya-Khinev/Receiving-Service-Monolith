package com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import com.waregang.receivingservice.common.utils.PaginationUtils;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivingErrorCode;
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
import java.util.Objects;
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
    public GoodsReceiptDetailsProjection getReceiptDetails(UUID receiptId, String warehouseId) {
        ensureReceiptOwned(receiptId, warehouseId);

        List<ReceivedUnitDetailsProjection> units = goodsReceiptQueryRepository.findUnitDetailsByReceiptId(receiptId);
        List<ReceivedContentDetailsProjection> contents = goodsReceiptQueryRepository.findContentDetailsByReceiptId(receiptId);

        return new GoodsReceiptDetailsProjection(units, contents);
    }

    @Transactional(readOnly = true)
    public Page<ReceivedUnitDetailsProjection> getReceivedUnits(
            UUID receiptId,
            @Nullable String parentLpn,
            Pageable pageable,
            String warehouseId
    ) {
        ensureReceiptOwned(receiptId, warehouseId);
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
    public List<SkuQuantityDto> getReceivedUnitContents(UUID receiptId, UUID unitId, String warehouseId) {
        List<SkuQuantityDto> contents = goodsReceiptQueryRepository.findUnitContents(receiptId, unitId, warehouseId);
        if (!contents.isEmpty()) {
            return contents;
        }

        ensureReceiptOwned(receiptId, warehouseId);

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

    private void ensureReceiptOwned(UUID receiptId, String warehouseId) {
        String receiptWarehouseId = goodsReceiptQueryRepository.findWarehouseIdById(receiptId)
                .orElseThrow(() -> AppException.of(ReceivingErrorCode.RECEIPT_NOT_FOUND)
                        .with(RECEIPT_ID, receiptId));

        if (!Objects.equals(warehouseId, receiptWarehouseId)) {
            throw AppException.of(ReceivingErrorCode.WAREHOUSE_MISMATCH)
                    .with("actual_wh", warehouseId)
                    .with("expected_wh", receiptWarehouseId);
        }
    }
}
