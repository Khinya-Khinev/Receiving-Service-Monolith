package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto.AsnDetailsResponse;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto.AsnSummaryResponse;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receiving_service.advancedshippingnotice.internal.adapter.web.dto.CreateAsnResponse;
import com.waregang.receiving_service.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ValidationErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/receiving-service/asns")
@Validated
public class AdvancedShippingNoticeController {

    private final AsnCommandService commandService;
    private final AsnQueryService queryService;

    private static final Set<String> ALLOWED_SORT_PROPERTIES =
            Set.of("arrivalTimeline.expected", "arrivalTimeline.actual", "status", "vendorName", "receivingMode");

    @PreAuthorize("hasAuthority('MANAGER')")
    @PostMapping
    public ResponseEntity<CreateAsnResponse> createAsn(
            @Valid @RequestBody CreateAsnRequest request
    ) {
        UUID asnId = commandService.createAsn(request.toCommand());
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreateAsnResponse(asnId));
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping("/search")
    public ResponseEntity<Page<AsnSummaryResponse>> getAsnsWithFilters(
            @ParameterObject @PageableDefault(
                    size = 10,
                    page = 0,
                    direction = Sort.Direction.DESC,
                    sort = "arrivalTimeline.expected")
            Pageable pageable,

            @Past(message = "fromDate expected to be in the past")
            @RequestParam(name = "from_date", required = false)
            Instant fromDate,

            @RequestParam(name = "to_date", required = false)
            Instant toDate,

            @RequestParam(name = "status", required = false)
            AdvancedShippingNoticeStatus status,

            @Size(max = 50, message = "vendor must not exceed 50 characters")
            @RequestParam(name = "vendor", required = false)
            String vendorName
    ) {
        validateSort(pageable.getSort());
        validateDateRange(fromDate, toDate);

        AsnSearchCriteria criteria = new AsnSearchCriteria(fromDate, toDate, status, vendorName);
        Page<AsnSummaryResponse> page = queryService.search(pageable, criteria)
                .map(AsnSummaryResponse::from);

        return ResponseEntity.ok(page);
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping("/{asn_id}")
    public ResponseEntity<AsnSummaryResponse> getAsn(
            @PathVariable("asn_id") UUID asnId
    ) {
        return ResponseEntity.ok(AsnSummaryResponse.from(queryService.getById(asnId)));
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping("/{asn_id}/handling-units")
    public ResponseEntity<AsnDetailsResponse> getAsnDetails(
            @PathVariable("asn_id") UUID asnId
    ) {
        return ResponseEntity.ok(AsnDetailsResponse.from(queryService.getDetails(asnId)));
    }

    private void validateSort(Sort sort) {
        sort.forEach(order -> {
            if (!ALLOWED_SORT_PROPERTIES.contains(order.getProperty())) {
                throw AppException.of(ValidationErrorCode.INVALID_SORT_PROPERTY)
                        .with("sort", "Property '" + order.getProperty() + "' is not allowed");
            }
        });
    }

    private void validateDateRange(Instant fromDate, Instant toDate) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw AppException.of(ValidationErrorCode.INVALID_DATE_RANGE)
                    .with("toDate", "toDate must be after fromDate");
        }
    }
}
