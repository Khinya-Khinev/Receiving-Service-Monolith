package com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning;

import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.JoinReceivingResponse;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.LpnInAsnResponse;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.NavigationBackResponse;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.ScanContentQuantityRequest;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.ScanHandlingUnitResponse;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.SkuInAsnResponse;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.WorkerReceivingSessionResponse;
import com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto.WorkerStatisticsResponse;
import com.waregang.receiving_service.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receiving_service.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.ReceivingProcessQueryService;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection;
import com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection.WorkerStatisticsProjection;
import com.waregang.receiving_service.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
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
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping(ReceivingProcessController.BASE_URL)
@Validated
public class ReceivingProcessController {

    public static final String BASE_URL = "/api/receiving-service/receiving-sessions";

    private final ReceivingProcessCommandService commandService;
    private final ReceivingProcessQueryService queryService;

    @PreAuthorize("hasAuthority('WORKER')")
    @PostMapping("/{receiptId}/joins")
    public ResponseEntity<JoinReceivingResponse> joinReceiving(
            @PathVariable("receiptId") UUID receiptId,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        UUID workerSessionId = commandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        return ResponseEntity.status(HttpStatus.CREATED).body(new JoinReceivingResponse(workerSessionId));
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @PostMapping("/scans/{lpn}")
    public ResponseEntity<ScanHandlingUnitResponse> scanHandlingUnit(
            @NotBlank
            @Size(max = 50, message = "too long LPN")
            @PathVariable("lpn") String lpn,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        String currentPath = commandService.scanHandlingUnit(new ScanHandlingUnitCommand(lpn, worker));
        return ResponseEntity.status(HttpStatus.OK).body(new ScanHandlingUnitResponse(currentPath));
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @PostMapping("/scans/contents/{sku}")
    public ResponseEntity<Void> receiveContent(
            @NotBlank
            @Size(max = 50, message = "too long SKU")
            @PathVariable("sku") String sku,
            @Valid @RequestBody ScanContentQuantityRequest request,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        commandService.scanContent(new ScanContentCommand(sku, request.quantity(), worker));
        return ResponseEntity.ok().build();
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @PostMapping("/navigation/back")
    public ResponseEntity<NavigationBackResponse> getBackToPreviousUnit(
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        String currentPath = commandService.getBackToPreviousUnit(worker);
        return ResponseEntity.status(HttpStatus.OK).body(new NavigationBackResponse(currentPath));
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @PostMapping("/completion")
    public ResponseEntity<Void> completeWorkerSession(
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        commandService.completeWorkerSession(worker);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @GetMapping("/validations/lpn/{lpn}")
    public ResponseEntity<LpnInAsnResponse> checkIfLpnInAsn(
            @NotBlank
            @Size(max = 50, message = "too long LPN")
            @PathVariable("lpn") String lpn,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        boolean isInAsn = queryService.checkIfLpnInAsn(worker, lpn);
        return ResponseEntity.ok(new LpnInAsnResponse(lpn, isInAsn));
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @GetMapping("/validations/sku/{sku}")
    public ResponseEntity<SkuInAsnResponse> checkIfSkuInAsn(
            @NotBlank
            @Size(max = 50, message = "too long SKU")
            @PathVariable("sku") String sku,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        boolean isInAsn = queryService.checkIfSkuInAsn(worker, sku);
        return ResponseEntity.ok(new SkuInAsnResponse(sku, isInAsn));
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @GetMapping("/worker-sessions")
    public ResponseEntity<WorkerReceivingSessionResponse> getCurrentSessionInfo(
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        WorkerSessionProjection session = queryService.getCurrentSession(worker.id());
        return ResponseEntity.ok(new WorkerReceivingSessionResponse(
                session.id(),
                session.workerId(),
                session.receiptId(),
                session.asnId(),
                session.status(),
                session.receivingMode(),
                session.currentUnitLpnPath(),
                session.currentUnitId()
        ));
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @GetMapping("/daily-statistics")
    public ResponseEntity<WorkerStatisticsResponse> getWorkerStatistics(
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        LocalDate queryDate = LocalDate.now(ZoneOffset.UTC);
        WorkerStatisticsProjection stats = queryService.getWorkerStatistics(worker.id(), queryDate);
        return ResponseEntity.ok(new WorkerStatisticsResponse(stats.receiptsReceived(), stats.unitsScanned()));
    }
}
