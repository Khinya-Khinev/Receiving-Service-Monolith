package com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning;

import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.JoinReceivingResponse;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.LpnInAsnResponse;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.NavigationBackResponse;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.ScanContentQuantityRequest;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.ScanHandlingUnitResponse;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.SkuInAsnResponse;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.WorkerReceivingSessionResponse;
import com.waregang.receivingservice.receivingprocess.internal.adapter.web.scanning.dto.WorkerStatisticsResponse;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.ReceivingQueryService;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerSessionProjection;
import com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection.WorkerStatisticsProjection;
import com.waregang.receivingservice.security.UserPrincipal;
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

@Validated
@RestController
@RequestMapping(ReceivingProcessController.BASE_URL)
public class ReceivingProcessController {

    public static final String BASE_URL = "/api/receiving-service/receiving-sessions/{version}";

    private final ReceivingProcessCommandService commandService;
    private final ReceivingQueryService queryService;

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
    @PostMapping(path = "/scans/{lpn}", version = "2")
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
    @PostMapping(path = "/scans/{lpn}", version = "3")
    public ResponseEntity<ScanHandlingUnitResponse> scanAndValidateHandlingUnit(
            @NotBlank
            @Size(max = 50, message = "too long LPN")
            @PathVariable("lpn") String lpn,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        String currentPath = commandService.scanAndValidateHandlingUnit(new ScanHandlingUnitCommand(lpn, worker));
        return ResponseEntity.ok(new ScanHandlingUnitResponse(currentPath));
    }

//    TODO: Re-enable force-scan endpoint once force-scan override semantics (duplicate LPN / audit tracking) are finalized.
//    @PreAuthorize("hasAuthority('WORKER')")
//    @PostMapping(path = "/scans/{lpn}/force", version = "3")
//    public ResponseEntity<ScanHandlingUnitResponse> forceScanHandlingUnit(
//            @NotBlank
//            @Size(max = 50, message = "too long LPN")
//            @PathVariable("lpn") String lpn,
//            @AuthenticationPrincipal UserPrincipal worker
//    ) {
//        String currentPath = commandService.forceScanHandlingUnit(new ScanHandlingUnitCommand(lpn, worker));
//        return ResponseEntity.ok(new ScanHandlingUnitResponse(currentPath));
//    }

    @PreAuthorize("hasAuthority('WORKER')")
    @PostMapping(path = "/scans/contents/{sku}", version = "2")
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
    @PostMapping(path = "/scans/contents/{sku}", version = "3")
    public ResponseEntity<Void> scanAndValidateContent(
            @NotBlank
            @Size(max = 50, message = "too long SKU")
            @PathVariable("sku") String sku,
            @Valid @RequestBody ScanContentQuantityRequest request,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        commandService.scanAndValidateContent(new ScanContentCommand(sku, request.quantity(), worker));
        return ResponseEntity.ok().build();
    }

//    TODO: Re-enable force-scan content endpoint once force-scan override semantics and SKU container/quantity validation are finalized.
//    @PreAuthorize("hasAuthority('WORKER')")
//    @PostMapping(path = "/scans/contents/{sku}/force", version = "3")
//    public ResponseEntity<Void> forceScanContent(
//            @NotBlank
//            @Size(max = 50, message = "too long SKU")
//            @PathVariable("sku") String sku,
//            @Valid @RequestBody ScanContentQuantityRequest request,
//            @AuthenticationPrincipal UserPrincipal worker
//    ) {
//        commandService.forceScanContent(new ScanContentCommand(sku, request.quantity(), worker));
//        return ResponseEntity.ok().build();
//    }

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
    @GetMapping(path = "/validations/lpn/{lpn}", version = "2")
    public ResponseEntity<LpnInAsnResponse> checkIfLpnInAsn(
            @NotBlank
            @Size(max = 50, message = "too long LPN")
            @PathVariable("lpn") String lpn,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        queryService.checkIfLpnInAsn(worker, lpn);
        return ResponseEntity.ok().build();
    }

    @PreAuthorize("hasAuthority('WORKER')")
    @GetMapping(path = "/validations/sku/{sku}", version = "2")
    public ResponseEntity<SkuInAsnResponse> checkIfSkuInAsn(
            @NotBlank
            @Size(max = 50, message = "too long SKU")
            @PathVariable("sku") String sku,
            @AuthenticationPrincipal UserPrincipal worker
    ) {
        queryService.checkIfSkuInAsn(worker, sku);
        return ResponseEntity.ok().build();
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
