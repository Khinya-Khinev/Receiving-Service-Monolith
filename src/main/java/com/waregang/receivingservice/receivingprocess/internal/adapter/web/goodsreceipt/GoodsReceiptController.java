package com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.SkuQuantityDto;
import com.waregang.receivingservice.common.ValidationErrorCode;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto.GoodsReceiptDetailsResponse;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto.ReceivedContentDto;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto.ReceivedUnitDto;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto.StartReceivingRequest;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto.StartReceivingResponse;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingResult;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receivingservice.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@RequiredArgsConstructor
@Validated
@RestController
@RequestMapping("/api/receiving-service/goods-receipts/{version}")
public class GoodsReceiptController {

    private final GoodsReceiptCommandService commandService;
    private final GoodsReceiptQueryService queryService;

    private static final String PROP_STATUS = "status";

    private static final Set<String> ALLOWED_SORT_PROPERTIES =
            Set.of("id", PROP_STATUS, "warehouseId", "gateNumber", "receivingMode");
    private static final Set<String> ALLOWED_UNIT_SORT_PROPERTIES =
            Set.of("id", "lpn");

    @PostMapping(version = "2")
    @PreAuthorize("hasAuthority('MANAGER')")
    public ResponseEntity<StartReceivingResponse> startReceiving(
            @Valid @RequestBody StartReceivingRequest request,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        StartReceivingCommand command = new StartReceivingCommand(
                request.asnNumber(),
                request.gateNumber(),
                request.receivingMode(),
                manager.id(),
                manager.warehouseId()
        );
        StartReceivingResult result = commandService.startReceiving(command);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new StartReceivingResponse(result.receiptId(), result.mode()));
    }

    @PostMapping(path = "/{receipt-id}/closure", version = "2")
    @PreAuthorize("hasAuthority('MANAGER')")
    public ResponseEntity<Void> closeReceiving(
            @PathVariable(value = "receipt-id") UUID receiptId,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        commandService.closeReceiving(new CloseReceivingCommand(receiptId, manager.id(), manager.warehouseId()));

        return ResponseEntity.ok().build();
    }

    @PreAuthorize("hasAuthority('MANAGER') or hasAuthority('WORKER')")
    @GetMapping(version = "2")
    public ResponseEntity<Page<GoodsReceiptSummaryProjection>> getGoodsReceipts(
            @ParameterObject @PageableDefault(
                    size = 10,
                    page = 0,
                    direction = Sort.Direction.DESC,
                    sort = "id"
            ) Pageable pageable,

            @RequestParam(name = PROP_STATUS, required = false)
            GoodsReceiptStatus receiptStatus,

            @AuthenticationPrincipal
            UserPrincipal user
    ) {
        validateSort(pageable.getSort(), ALLOWED_SORT_PROPERTIES);

        GoodsReceiptSearchCriteria criteria = new GoodsReceiptSearchCriteria(user.warehouseId(), receiptStatus);
        return ResponseEntity.ok(queryService.findGoodsReceipts(criteria, pageable));
    }

    @PreAuthorize("hasAuthority('MANAGER') or hasAuthority('WORKER')")
    @GetMapping(version = "3")
    public ResponseEntity<CursorPageResponse<GoodsReceiptSummaryProjection>> getGoodsReceiptsCursor(
            @RequestParam(name = "cursor", required = false)
            String cursor,

            @Min(value = 1, message = "size must be at least 1")
            @Max(value = 100, message = "size must not exceed 100")
            @RequestParam(name = "size", defaultValue = "10")
            int size,

            @ParameterObject
            Sort sort,

            @RequestParam(name = PROP_STATUS, required = false)
            GoodsReceiptStatus receiptStatus,

            @AuthenticationPrincipal
            UserPrincipal user
    ) {
        validateSort(sort, ALLOWED_SORT_PROPERTIES);

        GoodsReceiptSearchCriteria criteria = new GoodsReceiptSearchCriteria(user.warehouseId(), receiptStatus);
        return ResponseEntity.ok(queryService.findGoodsReceiptsCursor(criteria, sort, size, cursor));
    }

    @PreAuthorize("hasAuthority('MANAGER')")
    @GetMapping(path = "/{receipt-id}/received-units", version = "2")
    public ResponseEntity<GoodsReceiptDetailsResponse> getReceiptDetails(
            @PathVariable(value = "receipt-id") UUID receiptId,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        GoodsReceiptDetailsProjection details = queryService.getReceiptDetails(receiptId, manager.warehouseId());

        List<ReceivedUnitDto> unitDtos = details.units().stream()
                .map(ReceivedUnitDto::from)
                .toList();
        List<ReceivedContentDto> contentDtos = details.contents().stream()
                .map(c -> new ReceivedContentDto(c.containerLpn(), c.sku(), c.quantity()))
                .toList();

        return ResponseEntity.ok(new GoodsReceiptDetailsResponse(unitDtos, contentDtos));
    }

    @PreAuthorize("hasAuthority('MANAGER') or hasAuthority('WORKER')")
    @GetMapping(path = "/{receipt-id}/received-units", version = "3")
    public ResponseEntity<CursorPageResponse<ReceivedUnitDto>> getReceivedUnits(
            @PathVariable(value = "receipt-id") UUID receiptId,

            @RequestParam(name = "cursor", required = false)
            String cursor,

            @Min(value = 1, message = "size must be at least 1")
            @Max(value = 100, message = "size must not exceed 100")
            @RequestParam(name = "size", defaultValue = "10")
            int size,

            @ParameterObject
            Sort sort,

            @Size(max = 50, message = "too long parent LPN")
            @RequestParam(name = "parent_lpn", required = false)
            String parentLpn,

            @AuthenticationPrincipal UserPrincipal user
    ) {
        validateSort(sort, ALLOWED_UNIT_SORT_PROPERTIES);

        CursorPageResponse<ReceivedUnitDto> page = queryService
                .getReceivedUnits(receiptId, parentLpn, sort, size, cursor, user.warehouseId())
                .map(ReceivedUnitDto::from);

        return ResponseEntity.ok(page);
    }

    @PreAuthorize("hasAuthority('MANAGER') or hasAuthority('WORKER')")
    @GetMapping(path = "/{receipt-id}/received-units/{unit_id}/contents", version = "3")
    public ResponseEntity<List<SkuQuantityDto>> getReceivedUnitContents(
            @PathVariable(value = "receipt-id") UUID receiptId,
            @PathVariable(value = "unit_id") UUID unitId,
            @AuthenticationPrincipal UserPrincipal user
    ) {
        return ResponseEntity.ok(queryService.getReceivedUnitContents(receiptId, unitId, user.warehouseId()));
    }

    private void validateSort(Sort sort, Set<String> allowedProperties) {
        sort.forEach(order -> {
            if (!allowedProperties.contains(order.getProperty())) {
                throw AppException.of(ValidationErrorCode.INVALID_SORT_PROPERTY)
                        .with("invalid_property", order.getProperty());
            }
        });
    }
}
