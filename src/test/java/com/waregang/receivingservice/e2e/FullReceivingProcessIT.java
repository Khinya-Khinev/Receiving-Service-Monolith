package com.waregang.receivingservice.e2e;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.ContentJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.persistance.AdvancedShippingNoticeRepositoryJpa;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.model.DiscrepanciesReport;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.discrepanciesreport.internal.model.DiscrepancyLine;
import com.waregang.receivingservice.discrepanciesreport.internal.model.DiscrepancyType;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.putaway.internal.adapter.ForwardPutAwayRequest;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingResult;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.WorkerReceivingSessionStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.WorkerReceivingSessionRepositoryJpa;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FullReceivingProcessIT extends BaseIT {

    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private AdvancedShippingNoticeRepositoryJpa asnRepositoryJpa;
    @Autowired private GoodsReceiptRepositoryJpa goodsReceiptRepositoryJpa;
    @Autowired private WorkerReceivingSessionRepositoryJpa workerSessionRepositoryJpa;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;
    @MockitoBean private SecurityContextRepository securityContextRepository;

    @Test
    void shouldCompleteFullReceivingWithNoDiscrepancies() {
        // 1. Подготовка пользователей
        UserPrincipal manager = UserPrincipalMother.manager("WH-001");
        UserPrincipal worker = UserPrincipalMother.worker("WH-001");

        // 2. Создание ASN
        String asnNumber = "ASN-123";
        String lpn = "LPN-PALLET-001";
        String sku = "SKU-123";
        Long expectedQty = 10L;

        CreateAsnRequest createRequest = new CreateAsnRequest(
                "EXT-123",
                asnNumber,
                "WH-001",
                "vendor name",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, sku, expectedQty))
        );

        UUID asnId = asnCommandService.createAsn(createRequest.toCommand(), manager.warehouseId());

        // 3. Открытие документа приемки
        StartReceivingCommand startCommand = new StartReceivingCommand(
                asnNumber, "GATE-01", ReceivingMode.ASN_MATCHING, manager.id(), manager.warehouseId()
        );
        StartReceivingResult startResult = goodsReceiptCommandService.startReceiving(startCommand);
        UUID receiptId = startResult.receiptId();

        // 4. Работник присоединяется
        UUID sessionId = receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));

        // 5. Сканирование LPN
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(lpn, worker));

        // 6. Сканирование содержимого
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku, expectedQty, worker));

        // 7. Завершение сессии
        receivingProcessCommandService.completeWorkerSession(worker);

        // 8. Закрытие документа
        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(receiptId, manager.id(), manager.warehouseId()));

        // 9. Проверки статусов
        AdvancedShippingNoticeJpa updatedAsn = asnRepositoryJpa.findByIdWithHandlingUnits(asnId).orElseThrow();
        assertThat(updatedAsn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.CLOSED);

        GoodsReceiptJpa receipt = goodsReceiptRepositoryJpa.findById(receiptId).orElseThrow();
        assertThat(receipt.getStatus()).isEqualTo(GoodsReceiptStatus.CLOSED);

        Optional<WorkerReceivingSessionJpa> session = workerSessionRepositoryJpa.findByWorkerId(worker.id());
        assertThat(session).isPresent();
        assertThat(session.get().getStatus()).isEqualTo(WorkerReceivingSessionStatus.COMPLETED);

        // Проверка сохранённых единиц и содержимого
        assertThat(updatedAsn.getHandlingUnits()).hasSize(1);
        HandlingUnitJpa unit = updatedAsn.getHandlingUnits().iterator().next();
        assertThat(unit.getLpn()).isEqualTo(lpn);

        assertThat(unit.getContents()).hasSize(1);
        ContentJpa contentJpa = unit.getContents().iterator().next();
        assertThat(contentJpa.getSku()).isEqualTo(sku);
        assertThat(contentJpa.getQuantity()).isEqualTo(expectedQty);

        // 10. Проверка интеграционных вызовов
        // Запрос на размещение отправлен (@ApplicationModuleListener выполняется асинхронно)
        ArgumentCaptor<ForwardPutAwayRequest> putAwayCaptor = ArgumentCaptor.forClass(ForwardPutAwayRequest.class);
        verify(inventoryPutAwayPort, timeout(5000).times(1)).forwardForPutAway(putAwayCaptor.capture());

        // Отчёт о расхождениях не отправлен (всё совпало)
        verify(discrepanciesReportPort, never()).sendReport(any());
        ForwardPutAwayRequest putAwayRequest = putAwayCaptor.getValue();
        assertThat(putAwayRequest.workerSessionId()).isEqualTo(sessionId);
        assertThat(putAwayRequest.receivedUnits()).hasSize(1);
        var rootDto = putAwayRequest.receivedUnits().getFirst();
        assertThat(rootDto.lpn()).isEqualTo(lpn);
        assertThat(rootDto.contents()).hasSize(1);
        assertThat(rootDto.contents().getFirst().sku()).isEqualTo(sku);
        assertThat(rootDto.contents().getFirst().quantity()).isEqualTo(expectedQty);
    }

    @Test
    void shouldProcessFullReceivingWithDiscrepancies() {
        // 1. Подготовка пользователей
        UserPrincipal manager = UserPrincipalMother.manager("WH-001");
        UserPrincipal worker = UserPrincipalMother.worker("WH-001");

        // 2. Создание ASN
        String asnNumber = "ASN-456";
        String lpn = "LPN-PALLET-002";
        String sku = "SKU-456";
        Long expectedQty = 10L;   // ожидаем 10
        Long actualQty = 7L;      // сканируем 7 → shortage

        CreateAsnRequest createRequest = new CreateAsnRequest(
                "EXT-456",
                asnNumber,
                "WH-001",
                "vendor name",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, sku, expectedQty))
        );

        UUID asnId = asnCommandService.createAsn(createRequest.toCommand(), manager.warehouseId());

        // 3. Открытие документа приемки
        StartReceivingCommand startCommand = new StartReceivingCommand(
                asnNumber, "GATE-02", ReceivingMode.ASN_MATCHING, manager.id(), manager.warehouseId()
        );
        StartReceivingResult startResult = goodsReceiptCommandService.startReceiving(startCommand);
        UUID receiptId = startResult.receiptId();

        // 4. Работник присоединяется
        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));

        // 5. Сканирование LPN
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(lpn, worker));

        // 6. Сканирование содержимого с меньшим количеством
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku, actualQty, worker));

        // 7. Завершение сессии
        receivingProcessCommandService.completeWorkerSession(worker);

        // 8. Закрытие документа
        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(receiptId, manager.id(), manager.warehouseId()));

        // 9. Проверки статусов
        AdvancedShippingNoticeJpa updatedAsn = asnRepositoryJpa.findByIdWithHandlingUnits(asnId).orElseThrow();
        assertThat(updatedAsn.getStatus()).isEqualTo(AdvancedShippingNoticeStatus.CLOSED);

        GoodsReceiptJpa receipt = goodsReceiptRepositoryJpa.findById(receiptId).orElseThrow();
        assertThat(receipt.getStatus()).isEqualTo(GoodsReceiptStatus.CLOSED);

        // 10. Проверка интеграционных вызовов
        // Отчёт о расхождениях должен быть отправлен (@ApplicationModuleListener выполняется асинхронно)
        ArgumentCaptor<DiscrepanciesReport> reportCaptor = ArgumentCaptor.forClass(DiscrepanciesReport.class);
        verify(discrepanciesReportPort, timeout(5000).times(1)).sendReport(reportCaptor.capture());
        DiscrepanciesReport report = reportCaptor.getValue();
        assertThat(report.goodsReceiptId()).isEqualTo(receiptId);
        assertThat(report.discrepancyLines()).hasSize(1);
        DiscrepancyLine discrepancy = report.discrepancyLines().getFirst();
        assertThat(discrepancy.sku()).isEqualTo(sku);
        assertThat(discrepancy.expected()).isEqualTo(expectedQty);
        assertThat(discrepancy.actual()).isEqualTo(actualQty);
        assertThat(discrepancy.type()).isEqualTo(DiscrepancyType.SHORTAGE);

        // Запрос на размещение также должен быть отправлен (даже при расхождениях)
        verify(inventoryPutAwayPort, timeout(5000).times(1)).forwardForPutAway(any(ForwardPutAwayRequest.class));
    }
}
