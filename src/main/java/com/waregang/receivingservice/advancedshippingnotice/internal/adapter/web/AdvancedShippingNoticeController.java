package com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.AsnDetailsResponse;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.AsnSummaryResponse;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.AsnInfoResponse;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.AsnUnitResponse;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnResponse;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnUnitSearchCriteria;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.common.ValidationErrorCode;
import com.waregang.receivingservice.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/receiving-service/asns/{version}")
@Validated
public class AdvancedShippingNoticeController {

    private final AsnCommandService commandService;
    private final AsnQueryService queryService;

    private static final String PROP_EXPECTED_ARRIVAL = "arrivalTimeline.expected";
    private static final String PROP_STATUS = "status";

    private static final Set<String> ALLOWED_SORT_PROPERTIES =
            Set.of("id", PROP_EXPECTED_ARRIVAL, "arrivalTimeline.actual", PROP_STATUS, "vendorName", "receivingMode");
    private static final Set<String> ALLOWED_CURSOR_SORT_PROPERTIES =
            Set.of("id", PROP_EXPECTED_ARRIVAL, PROP_STATUS, "vendorName", "receivingMode");
    private static final Set<String> ALLOWED_UNIT_SORT_PROPERTIES =
            Set.of("id", "lpn", "type");

    @PreAuthorize("hasAuthority('MANAGER')")
    @PostMapping(version = "2")
    public ResponseEntity<CreateAsnResponse> createAsn(
            @Valid @RequestBody CreateAsnRequest request,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        UUID asnId = commandService.createAsn(request.toCommand(), manager.warehouseId());
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreateAsnResponse(asnId));
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/search", version = "2")
    public ResponseEntity<Page<AsnInfoResponse>> getAsnsWithFilters(
            @ParameterObject @PageableDefault(
                    size = 10,
                    page = 0,
                    direction = Sort.Direction.DESC,
                    sort = PROP_EXPECTED_ARRIVAL)
            Pageable pageable,

            @Past(message = "fromDate expected to be in the past")
            @RequestParam(name = "from_date", required = false)
            Instant fromDate,

            @RequestParam(name = "to_date", required = false)
            Instant toDate,

            @RequestParam(name = PROP_STATUS, required = false)
            AdvancedShippingNoticeStatus status,

            @Size(max = 50, message = "vendor must not exceed 50 characters")
            @RequestParam(name = "vendor", required = false)
            String vendorName,

            @AuthenticationPrincipal UserPrincipal manager
    ) {
        validateSort(pageable.getSort(), ALLOWED_SORT_PROPERTIES);
        validateDateRange(fromDate, toDate);

        AsnSearchCriteria criteria = new AsnSearchCriteria(fromDate, toDate, status, vendorName, manager.warehouseId());
        Page<AsnInfoResponse> page = queryService
                .search(pageable, criteria)
                .map(AsnInfoResponse::from);

        return ResponseEntity.ok(page);
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/search", version = "3")
    public ResponseEntity<CursorPageResponse<AsnInfoResponse>> searchAsnsCursor(
            @RequestParam(name = "cursor", required = false)
            String cursor,

            @Min(value = 1, message = "size must be at least 1")
            @Max(value = 100, message = "size must not exceed 100")
            @RequestParam(name = "size", defaultValue = "10")
            int size,

            @ParameterObject
            Sort sort,

            @Past(message = "fromDate expected to be in the past")
            @RequestParam(name = "from_date", required = false)
            Instant fromDate,

            @RequestParam(name = "to_date", required = false)
            Instant toDate,

            @RequestParam(name = PROP_STATUS, required = false)
            AdvancedShippingNoticeStatus status,

            @Size(max = 50, message = "vendor must not exceed 50 characters")
            @RequestParam(name = "vendor", required = false)
            String vendorName,

            @AuthenticationPrincipal UserPrincipal manager
    ) {
        validateSort(sort, ALLOWED_CURSOR_SORT_PROPERTIES);
        validateDateRange(fromDate, toDate);

        AsnSearchCriteria criteria = new AsnSearchCriteria(fromDate, toDate, status, vendorName, manager.warehouseId());
        CursorPageResponse<AsnInfoResponse> page = queryService
                .searchCursor(criteria, sort, size, cursor)
                .map(AsnInfoResponse::from);

        return ResponseEntity.ok(page);
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/{asn_id}", version = "2")
    public ResponseEntity<AsnInfoResponse> getAsn(
            @PathVariable("asn_id") UUID asnId,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        return ResponseEntity
                .ok(AsnInfoResponse.from(queryService.getById(asnId, manager.warehouseId())));
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/{asn_id}/summary", version = "3")
    public ResponseEntity<AsnSummaryResponse> getAsnSummary(
            @PathVariable("asn_id") UUID asnId,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        return ResponseEntity
                .ok(AsnSummaryResponse.from(queryService.getSummaryById(asnId, manager.warehouseId())));
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/{asn_id}/handling-units", version = "2")
    public ResponseEntity<AsnDetailsResponse> getAsnDetails(
            @PathVariable("asn_id") UUID asnId,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        return ResponseEntity
                .ok(AsnDetailsResponse.from(queryService.getAsnDetails(asnId, manager.warehouseId())));
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/{asn_id}/handling-units", version = "3")
    public ResponseEntity<CursorPageResponse<AsnUnitResponse>> getHandlingUnits(
            @PathVariable("asn_id") UUID asnId,

            @RequestParam(name = "cursor", required = false)
            String cursor,

            @Min(value = 1, message = "size must be at least 1")
            @Max(value = 100, message = "size must not exceed 100")
            @RequestParam(name = "size", defaultValue = "10")
            int size,

            @ParameterObject
            Sort sort,

            @RequestParam(name = "type", required = false)
            HandlingUnitType type,

            @Size(max = 50, message = "parentLpn must not exceed 50 characters")
            @RequestParam(name = "parent_lpn", required = false)
            String parentLpn,

            @AuthenticationPrincipal UserPrincipal manager
    ) {
        validateSort(sort, ALLOWED_UNIT_SORT_PROPERTIES);

        AsnUnitSearchCriteria criteria = new AsnUnitSearchCriteria(type, parentLpn);
        CursorPageResponse<AsnUnitResponse> page = queryService
                .getHandlingUnits(asnId, criteria, sort, size, cursor, manager.warehouseId())
                .map(AsnUnitResponse::from);

        return ResponseEntity.ok(page);
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/{asn_id}/handling-units/{unit_id}/contents", version = "3")
    public ResponseEntity<List<SkuQuantityDto>> getHandlingUnitContents(
            @PathVariable("asn_id") UUID asnId,
            @PathVariable("unit_id") UUID unitId,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        return ResponseEntity.ok(queryService.getHandlingUnitContents(asnId, unitId, manager.warehouseId()));
    }

    private void validateSort(Sort sort, Set<String> allowedProperties) {
        sort.forEach(order -> {
            if (!allowedProperties.contains(order.getProperty())) {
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
