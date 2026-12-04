package com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receiving_service.common.internal.exception_handling.error_code.ValidationErrorCode;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto.GoodsReceiptDetailsResponse;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto.ReceivedContentDto;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto.ReceivedUnitDto;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto.StartReceivingRequest;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.goodsreceipt.dto.StartReceivingResponse;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingResult;
import com.waregang.receiving_service.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.GoodsReceiptQueryService;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptDetailsProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import com.waregang.receiving_service.security.UserPrincipal;
import jakarta.validation.Valid;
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
@RestController
@RequestMapping("/api/receiving-service/goods-receipts")
public class GoodsReceiptController {

    private final GoodsReceiptCommandService commandService;
    private final GoodsReceiptQueryService queryService;

    private static final Set<String> ALLOWED_SORT_PROPERTIES =
            Set.of("status", "warehouseId", "gateNumber", "receivingMode");

    @PostMapping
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

    @PostMapping("/{receipt-id}/closure")
    @PreAuthorize("hasAuthority('MANAGER')")
    public ResponseEntity<Void> closeReceiving(
            @PathVariable(value = "receipt-id") UUID receiptId,
            @AuthenticationPrincipal UserPrincipal manager
    ) {
        commandService.closeReceiving(new CloseReceivingCommand(receiptId, manager.id()));

        return ResponseEntity.ok().build();
    }

    @PreAuthorize("hasAuthority('MANAGER') or hasAuthority('WORKER')")
    @GetMapping
    public ResponseEntity<Page<GoodsReceiptSummaryProjection>> getGoodsReceipts(
            @ParameterObject @PageableDefault(
                    size = 10,
                    page = 0,
                    direction = Sort.Direction.DESC
            ) Pageable pageable,

            @RequestParam(name = "status", required = false)
            GoodsReceiptStatus receiptStatus,

            @AuthenticationPrincipal
            UserPrincipal user
    ) {
        validateSort(pageable.getSort());

        GoodsReceiptSearchCriteria criteria = new GoodsReceiptSearchCriteria(user.warehouseId(), receiptStatus);
        return ResponseEntity.ok(queryService.findGoodsReceipts(criteria, pageable));
    }

    private void validateSort(Sort sort) {
        sort.forEach(order -> {
            if (!ALLOWED_SORT_PROPERTIES.contains(order.getProperty())) {
                throw AppException.of(ValidationErrorCode.INVALID_SORT_PROPERTY)
                        .with("invalid_property", order.getProperty());
            }
        });
    }

    @GetMapping("/{receipt-id}/received-units")
    public ResponseEntity<GoodsReceiptDetailsResponse> getReceiptDetails(
            @PathVariable(value = "receipt-id") UUID receiptId
    ) {
        GoodsReceiptDetailsProjection details = queryService.getReceiptDetails(receiptId);

        List<ReceivedUnitDto> unitDtos = details.units().stream()
                .map(u -> new ReceivedUnitDto(u.unitType(), u.lpn(), u.parentLpn()))
                .toList();
        List<ReceivedContentDto> contentDtos = details.contents().stream()
                .map(c -> new ReceivedContentDto(c.containerLpn(), c.sku(), c.quantity()))
                .toList();

        return ResponseEntity.ok(new GoodsReceiptDetailsResponse(unitDtos, contentDtos));
    }
}
