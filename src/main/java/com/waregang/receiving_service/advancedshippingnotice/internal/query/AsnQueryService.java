package com.waregang.receiving_service.advancedshippingnotice.internal.query;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.query.AsnQueryRepository;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.query.AsnSearchQueryRepository;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.persistance.ContentRepositoryJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.persistance.HandlingUnitRepositoryJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnContentProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnDetailsProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.receivingprocess.AsnInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
@Transactional(readOnly = true)
public class AsnQueryService {

    private static final String ASN_ID = "asn_id";

    private final AsnQueryRepository asnQueryRepository;
    private final AsnSearchQueryRepository asnSearchQueryRepository;
    private final HandlingUnitRepositoryJpa huRepositoryJpa;
    private final ContentRepositoryJpa contentRepositoryJpa;

    public AsnSummaryProjection getById(UUID asnId) {
        return asnQueryRepository.findSummaryById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));
    }

    public Page<AsnSummaryProjection> search(Pageable pageable, AsnSearchCriteria criteria) {
        return asnSearchQueryRepository.searchSummaries(criteria, pageable);
    }

    public AsnDetailsProjection getDetails(UUID asnId) {
        if (!asnQueryRepository.existsById(asnId)) {
            throw AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                    .with(ASN_ID, asnId);
        }

        List<AsnUnitProjection> units = asnQueryRepository.findUnitProjectionsByAsnId(asnId);
        List<AsnContentProjection> contents = asnQueryRepository.findContentProjectionsByAsnId(asnId);

        return new AsnDetailsProjection(units, contents);
    }

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public AsnInfo getAsnInfoById(UUID asnId) {
        return asnQueryRepository.findAsnInfoById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));
    }

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public void validateScannedHuAgainstAsn(String scannedLpn, UUID asnId) {
        if (!huRepositoryJpa.existsByLpnAndAsn_Id(scannedLpn, asnId)) {
            throw AppException.of(AsnErrorCode.LPN_NOT_IN_ASN)
                    .with("scanned_lpn", scannedLpn)
                    .with(ASN_ID, asnId);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public void validateScannedContentAgainstAsn(String scannedSku, UUID asnId) {
        if (!contentRepositoryJpa.existsBySkuAndAsn_Id(scannedSku, asnId)) {
            throw AppException.of(AsnErrorCode.SKU_NOT_IN_ASN)
                    .with("scanned_sku", scannedSku)
                    .with(ASN_ID, asnId);
        }
    }

    public List<SkuQuantityDto> findExpectedSkuQuantities(UUID asnId) {
        return asnQueryRepository.findExpectedSkuQuantities(asnId);
    }
}
