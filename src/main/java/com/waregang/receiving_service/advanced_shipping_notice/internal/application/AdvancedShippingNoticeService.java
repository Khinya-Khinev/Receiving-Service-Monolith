package com.waregang.receiving_service.advanced_shipping_notice.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.discrepancies.AsnDiscrepancyPort;
import com.waregang.receiving_service.receiving_process.AsnInfo;
import com.waregang.receiving_service.receiving_process.AsnPort;
import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.AsnErrorCode;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.AsnDetailsResponse;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.CreateAsnRequest;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.CreateAsnResponse;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.CreateContentRequest;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.CreateUnitRequest;
import com.waregang.receiving_service.advanced_shipping_notice.internal.domain.model.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.infrastructure.jpa_repositories.AdvancedShippingNoticeRepositoryJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.infrastructure.jpa_repositories.ContentRepositoryJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.infrastructure.jpa_repositories.HandlingUnitRepositoryJpa;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.AsnFilters;
import com.waregang.receiving_service.advanced_shipping_notice.internal.api.dto.AsnResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static com.waregang.receiving_service.advanced_shipping_notice.internal.infrastructure.specifications.AdvancedShippingNoticeSpecification.*;

@RequiredArgsConstructor
@Service
public class AdvancedShippingNoticeService implements AsnPort, AsnDiscrepancyPort {

    private static final String ASN_ID = "asn_id";

    private final AdvancedShippingNoticeRepositoryJpa asnRepository;
    private final HandlingUnitRepositoryJpa huRepositoryJpa;
    private final ContentRepositoryJpa contentRepositoryJpa;

    private final AdvancedShippingNoticeMapper mapper;

    @Transactional
    public CreateAsnResponse createAsn(CreateAsnRequest request) {
        AdvancedShippingNoticeJpa asn = asnRepository.save(mapper.toEntity(request));
        return new CreateAsnResponse(asn.getId());
    }

    @Transactional(readOnly = true)
    public AsnDetailsResponse getAsnDetails(UUID asnId) {
        AdvancedShippingNoticeJpa asn = asnRepository.findByIdWithHandlingUnits(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));

        List<CreateUnitRequest> unitRequests = asn.getHandlingUnits().stream()
                .map(unit -> new CreateUnitRequest(
                        unit.getType().name(),
                        unit.getLpn(),
                        unit.getParentUnit() != null ? unit.getParentUnit().getLpn() : null
                ))
                .toList();

        List<CreateContentRequest> contentRequests = asn.getHandlingUnits().stream()
                .flatMap(unit -> unit.getContents().stream())
                .map(content -> new CreateContentRequest(
                        content.getContainerUnit().getLpn(),
                        content.getSku(),
                        content.getQuantity()
                ))
                .toList();

        return new AsnDetailsResponse(unitRequests, contentRequests);
    }


    @Transactional
    public AdvancedShippingNoticeJpa findById(UUID asnId) {
        return fetchAsn(asnId);
    }

    @Transactional(readOnly = true)
    public Page<AsnResponse> findAsnsWithFilters(
            Pageable pageable,
            AsnFilters filters
    ) {
        var spec = Specification
                .where(expectedArrivalAfter(filters.fromDate()))
                .and(expectedArrivalBefore(filters.toDate()))
                .and(hasStatus(filters.status()))
                .and(hasVendorName(filters.vendorName()));

        return asnRepository.findAll(spec, pageable)
                .map(mapper::toAsnResponse);
    }


    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AsnInfo findAndMarkAsArrived(String asnNumber, String managerWarehouseId) {
        AdvancedShippingNoticeJpa asn = fetchAsn(asnNumber);
        asn.markAsArrived(managerWarehouseId);
        return toAsnInfo(asn);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public AsnInfo getAsnInfoById(UUID asnId) {
        return toAsnInfo(fetchAsn(asnId));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public void validateScannedHuAgainstAsn(String scannedLpn, UUID asnId) {
        if (!huRepositoryJpa.existsByLpnAndAsn_Id(scannedLpn, asnId)) {
            throw AppException.of(AsnErrorCode.LPN_NOT_IN_ASN)
                    .with("scanned_lpn", scannedLpn)
                    .with(ASN_ID, asnId);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public void validateScannedContentAgainstAsn(String scannedSku, UUID asnId) {
        if (!contentRepositoryJpa.existsBySkuAndAsn_Id(scannedSku, asnId)) {
            throw AppException.of(AsnErrorCode.SKU_NOT_IN_ASN)
                    .with("scanned_sku", scannedSku)
                    .with(ASN_ID, asnId);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void closeAsn(UUID asnId) {
        AdvancedShippingNoticeJpa asn = asnRepository.findById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));

        asn.close();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SkuQuantityDto> findExpectedSkuQuantities(UUID asnId) {
        return asnRepository.findExpectedSkuQuantities(asnId);
    }

    private AdvancedShippingNoticeJpa fetchAsn(String asnNumber) {
        return asnRepository.findByAsnNumber(asnNumber)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with("asn_number", asnNumber));
    }

    private AdvancedShippingNoticeJpa fetchAsn(UUID asnId) {
        return asnRepository.findById(asnId)
                .orElseThrow(() -> AppException.of(AsnErrorCode.ASN_NOT_FOUND)
                        .with(ASN_ID, asnId));
    }

    private AsnInfo toAsnInfo(AdvancedShippingNoticeJpa asn) {
        return new AsnInfo(
                asn.getId(),
                asn.getWarehouseId(),
                asn.getReceivingMode(),
                asn.getAsnNumber()
        );
    }
}