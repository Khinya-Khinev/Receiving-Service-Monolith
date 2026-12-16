package com.waregang.receivingservice.advancedshippingnotice.internal.query;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AsnErrorCode;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.AsnQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.AsnSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.HandlingUnitSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.ContentRepositoryJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.HandlingUnitRepositoryJpa;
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
import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;
import com.waregang.receivingservice.receivingprocess.dto.ReceivedTotalsDto;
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
public class AsnQueryService {

    private static final String ASN_ID = "asn_id";
    private static final String UNIT_ID = "unit_id";

    private final AsnQueryRepository asnQueryRepository;
    private final AsnSearchQueryRepository asnSearchQueryRepository;
    private final HandlingUnitSearchQueryRepository handlingUnitSearchQueryRepository;
    private final HandlingUnitRepositoryJpa huRepositoryJpa;
    private final ContentRepositoryJpa contentRepositoryJpa;
    private final ReceivingTotalsApi receivingTotalsApi;

    @Transactional(readOnly = true)
    public AsnSummaryProjection getById(UUID asnId, String warehouseId) {
        ensureAsnOwned(asnId, warehouseId);
        return asnQueryRepository.findSummaryById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));
    }

    @Transactional(readOnly = true)
    public AsnExtendedSummaryProjection getSummaryById(UUID asnId, String warehouseId) {
        ensureAsnOwned(asnId, warehouseId);
        AsnExpectedSummaryProjection expected = asnQueryRepository.findExpectedSummaryById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));
        ReceivedTotalsDto received = receivingTotalsApi.findReceivedTotalsByAsnId(asnId);

        return new AsnExtendedSummaryProjection(
                expected.id(),
                expected.asnNumber(),
                expected.vendorName(),
                expected.status(),
                expected.expectedArrivalDate(),
                expected.actualArrivalDate(),
                expected.totalHandlingUnits(),
                received.receivedHandlingUnits(),
                expected.totalQty(),
                received.receivedQty()
        );
    }

    @Transactional(readOnly = true)
    public Page<AsnSummaryProjection> search(Pageable pageable, AsnSearchCriteria criteria) {
        return asnSearchQueryRepository.searchSummaries(criteria, pageable);
    }

    @Transactional(readOnly = true)
    public CursorPageResponse<AsnSummaryProjection> searchCursor(
            AsnSearchCriteria criteria,
            Sort sort,
            int limit,
            @Nullable String cursor
    ) {
        return asnSearchQueryRepository.searchSummariesCursor(criteria, sort, limit, cursor);
    }

    @Transactional(readOnly = true)
    public AsnDetailsProjection getAsnDetails(UUID asnId, String warehouseId) {
        ensureAsnOwned(asnId, warehouseId);

        List<AsnUnitProjection> units = asnQueryRepository.findUnitProjectionsByAsnId(asnId);
        List<AsnContentProjection> contents = asnQueryRepository.findContentProjectionsByAsnId(asnId);

        return new AsnDetailsProjection(units, contents);
    }

    @Transactional(readOnly = true)
    public CursorPageResponse<AsnUnitProjection> getHandlingUnits(
            UUID asnId,
            AsnUnitSearchCriteria criteria,
            Sort sort,
            int limit,
            @Nullable String cursor,
            String warehouseId
    ) {
        ensureAsnOwned(asnId, warehouseId);
        return handlingUnitSearchQueryRepository.searchUnitsCursor(asnId, criteria, sort, limit, cursor);
    }

    @Transactional(readOnly = true)
    public List<SkuQuantityDto> getHandlingUnitContents(UUID asnId, UUID unitId, String warehouseId) {
        List<SkuQuantityDto> contents = asnQueryRepository.findUnitContents(asnId, unitId, warehouseId);
        if (!contents.isEmpty()) {
            return contents;
        }

        ensureAsnOwned(asnId, warehouseId);

        if (!huRepositoryJpa.existsByIdAndAsn_Id(unitId, asnId)) {
            throw AppException.of(AsnErrorCode.HANDLING_UNIT_NOT_FOUND)
                    .with(ASN_ID, asnId)
                    .with(UNIT_ID, unitId);
        }

        return contents;
    }

    private void ensureAsnOwned(UUID asnId, String warehouseId) {
        String asnWarehouseId = asnQueryRepository.findWarehouseIdById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));

        if (!Objects.equals(warehouseId, asnWarehouseId)) {
            throw AppException.of(AsnErrorCode.WAREHOUSE_MISMATCH)
                    .with("actual_wh", warehouseId)
                    .with("expected_wh", asnWarehouseId);
        }
    }

    @Transactional(readOnly = true)
    public AsnInfo getAsnInfoById(UUID asnId) {
        return asnQueryRepository.findAsnInfoById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));
    }

    @Transactional(readOnly = true)
    public void validateLpnAgainstAsn(String scannedLpn, UUID asnId) {
        if (!huRepositoryJpa.existsByLpnAndAsn_Id(scannedLpn, asnId)) {
            throw AppException.of(AsnErrorCode.LPN_NOT_IN_ASN)
                    .with("scanned_lpn", scannedLpn)
                    .with(ASN_ID, asnId);
        }
    }

    @Transactional(readOnly = true)
    public void validateSkuAgainstAsn(String scannedSku, UUID asnId) {
        if (!contentRepositoryJpa.existsBySkuAndAsn_Id(scannedSku, asnId)) {
            throw AppException.of(AsnErrorCode.SKU_NOT_IN_ASN)
                    .with("scanned_sku", scannedSku)
                    .with(ASN_ID, asnId);
        }
    }

    @Transactional(readOnly = true)
    public List<SkuQuantityDto> findExpectedSkuQuantities(UUID asnId) {
        return asnQueryRepository.findExpectedSkuQuantities(asnId);
    }
}
