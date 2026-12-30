package com.waregang.receivingservice.modulith;

import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateAsnRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateContentRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.adapter.web.dto.CreateUnitRequest;
import com.waregang.receivingservice.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.discrepanciesreport.internal.application.DiscrepanciesReportPort;
import com.waregang.receivingservice.putaway.internal.ExternalInventoryPutAwayPort;
import com.waregang.receivingservice.receivingprocess.event.ClosedGoodsReceiptEvent;
import com.waregang.receivingservice.receivingprocess.event.WorkerSessionClosedEvent;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.GoodsReceiptCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.CloseReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.goodsreceipt.dto.StartReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.ReceivingProcessCommandService;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.JoinReceivingCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanContentCommand;
import com.waregang.receivingservice.receivingprocess.internal.command.scanning.dto.ScanHandlingUnitCommand;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.jpa_repositories.GoodsReceiptRepositoryJpa;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ModulithEventOutboxIT extends BaseIT {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String GATE_NUMBER = "GATE-01";
    private static final Duration EVENT_WAIT_TIMEOUT = Duration.ofSeconds(5);

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JsonMapper jsonMapper;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;
    @Autowired private GoodsReceiptRepositoryJpa goodsReceiptRepositoryJpa;
    @Autowired private CompletedEventPublications completedEventPublications;
    @Autowired private FailedEventPublications failedEventPublications;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ApplicationEventPublisher eventPublisher;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;
    @MockitoBean private SecurityContextRepository securityContextRepository;

    @BeforeEach
    void cleanOutboxTables() {
        jdbcTemplate.execute("TRUNCATE TABLE event_publication");
    }

    @Test
    void completeWorkerSession_validSession_storesAndCompletesWorkerSessionClosedEventInOutbox() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 10L);

        receivingProcessCommandService.completeWorkerSession(fixture.worker());

        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        Map<String, Object> row = findSinglePublicationRow(WorkerSessionClosedEvent.class);
        assertThat(row.get("listener_id").toString()).contains("WorkerSessionEventListener");
        assertThat(row.get("publication_date")).isNotNull();
        assertThat(row.get("completion_date")).isNotNull();
        assertThat(row)
                .containsEntry("event_type", WorkerSessionClosedEvent.class.getName())
                .containsEntry("status", "COMPLETED")
                .containsEntry("completion_attempts", 1);

        WorkerSessionClosedEvent serialized = jsonMapper.readValue(
                row.get("serialized_event").toString(),
                WorkerSessionClosedEvent.class
        );

        assertThat(serialized.workerSessionId()).isEqualTo(fixture.sessionId());
        assertThat(serialized.completedAt()).isNotNull();

        List<WorkerSessionClosedEvent> completedEvents = completedEventPublications.findAll().stream()
                .map(EventPublication::getEvent)
                .filter(WorkerSessionClosedEvent.class::isInstance)
                .map(WorkerSessionClosedEvent.class::cast)
                .toList();
        assertThat(completedEvents)
                .extracting(WorkerSessionClosedEvent::workerSessionId)
                .containsExactly(fixture.sessionId());

        verify(inventoryPutAwayPort, times(1)).forwardForPutAway(any());
    }

    @Test
    void closeReceiving_withDiscrepancies_storesAndCompletesClosedGoodsReceiptEventInOutbox() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 7L);
        receivingProcessCommandService.completeWorkerSession(fixture.worker());
        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(fixture.receiptId(), fixture.manager().id(), fixture.manager().warehouseId()));

        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "COMPLETED");

        Map<String, Object> row = findSinglePublicationRow(ClosedGoodsReceiptEvent.class);
        assertThat(row.get("listener_id").toString()).contains("GoodsReceiptEventListener");
        assertThat(row.get("publication_date")).isNotNull();
        assertThat(row.get("completion_date")).isNotNull();
        assertThat(row)
                .containsEntry("event_type", ClosedGoodsReceiptEvent.class.getName())
                .containsEntry("status", "COMPLETED")
                .containsEntry("completion_attempts", 1);

        ClosedGoodsReceiptEvent serialized = jsonMapper.readValue(
                row.get("serialized_event").toString(),
                ClosedGoodsReceiptEvent.class
        );
        assertThat(serialized).isEqualTo(new ClosedGoodsReceiptEvent(fixture.receiptId(), fixture.asnId(), GATE_NUMBER));

        verify(discrepanciesReportPort, times(1)).sendReport(any());
    }

    @Test
    void publishEvent_transactionRollsBack_doesNotPersistOutboxRowOrInvokeListener() {
        ClosedGoodsReceiptEvent event = new ClosedGoodsReceiptEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                GATE_NUMBER
        );

        transactionTemplate.executeWithoutResult(status -> {
            eventPublisher.publishEvent(event);
            status.setRollbackOnly();
        });

        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM event_publication", Integer.class);
        assertThat(count).isZero();
        verifyNoInteractions(discrepanciesReportPort);
    }

    @Test
    void closeReceiving_listenerFails_persistsFailedPublicationAndResubmitsSuccessfully() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 7L);
        receivingProcessCommandService.completeWorkerSession(fixture.worker());
        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        doThrow(new IllegalStateException("downstream unavailable"))
                .doNothing()
                .when(discrepanciesReportPort)
                .sendReport(any());

        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(fixture.receiptId(), fixture.manager().id(), fixture.manager().warehouseId()));

        assertThat(goodsReceiptRepositoryJpa.findById(fixture.receiptId()))
                .get()
                .extracting(GoodsReceiptJpa::getStatus)
                .isEqualTo(GoodsReceiptStatus.CLOSED);

        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "FAILED");

        Map<String, Object> failedRow = findSinglePublicationRow(ClosedGoodsReceiptEvent.class);
        assertThat(failedRow.get("completion_date")).isNull();
        assertThat(failedRow)
                .containsEntry("status", "FAILED")
                .containsEntry("completion_attempts", 1);

        failedEventPublications.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO));

        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "COMPLETED");

        Map<String, Object> completedRow = findSinglePublicationRow(ClosedGoodsReceiptEvent.class);
        assertThat(completedRow.get("completion_date")).isNotNull();
        assertThat(completedRow.get("last_resubmission_date")).isNotNull();
        assertThat(completedRow)
                .containsEntry("status", "COMPLETED")
                .containsEntry("completion_attempts", 2);

        verify(discrepanciesReportPort, times(2)).sendReport(any());
    }

    @Test
    void completeWorkerSession_listenerFails_persistsFailedPublicationAndResubmitsSuccessfully() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 10L);

        doThrow(new IllegalStateException("putaway unavailable"))
                .doNothing()
                .when(inventoryPutAwayPort)
                .forwardForPutAway(any());

        receivingProcessCommandService.completeWorkerSession(fixture.worker());

        awaitPublicationStatus(WorkerSessionClosedEvent.class, "FAILED");

        Map<String, Object> failedRow = findSinglePublicationRow(WorkerSessionClosedEvent.class);
        assertThat(failedRow.get("completion_date")).isNull();
        assertThat(failedRow)
                .containsEntry("status", "FAILED")
                .containsEntry("completion_attempts", 1);

        doNothing().when(inventoryPutAwayPort).forwardForPutAway(any());
        failedEventPublications.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO));

        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        Map<String, Object> completedRow = findSinglePublicationRow(WorkerSessionClosedEvent.class);
        assertThat(completedRow.get("completion_date")).isNotNull();
        assertThat(completedRow.get("last_resubmission_date")).isNotNull();
        assertThat(completedRow)
                .containsEntry("status", "COMPLETED")
                .containsEntry("completion_attempts", 2);

        verify(inventoryPutAwayPort, times(2)).forwardForPutAway(any());
    }

    private ReceivingFixture startReceivingAndScan(long expectedQty, long scannedQty) {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        String uniqueSuffix = UUID.randomUUID().toString().substring(0, 8);
        String asnNumber = "ASN-" + uniqueSuffix;
        String lpn = "LPN-" + uniqueSuffix;
        String sku = "SKU-" + uniqueSuffix;

        UUID asnId = asnCommandService.createAsn(new CreateAsnRequest(
                "EXT-" + uniqueSuffix,
                asnNumber,
                WAREHOUSE_ID,
                "vendor",
                Instant.now().plus(1, ChronoUnit.DAYS),
                List.of(new CreateUnitRequest("PALLET", lpn, null)),
                List.of(new CreateContentRequest(lpn, sku, expectedQty))
        ).toCommand(), WAREHOUSE_ID);

        UUID receiptId = goodsReceiptCommandService.startReceiving(
                new StartReceivingCommand(asnNumber, GATE_NUMBER, ReceivingMode.ASN_MATCHING, manager.id(), WAREHOUSE_ID)
        ).receiptId();

        UUID sessionId = receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(lpn, worker));
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku, scannedQty, worker));

        return new ReceivingFixture(manager, worker, asnId, receiptId, sessionId);
    }

    private void awaitPublicationStatus(Class<?> eventType, String expectedStatus) {
        await().atMost(EVENT_WAIT_TIMEOUT).untilAsserted(() -> {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT status FROM event_publication WHERE event_type = ?",
                    eventType.getName()
            );
            assertThat(rows).hasSize(1);
            assertThat(rows.getFirst()).containsEntry("status", expectedStatus);
        });
    }

    private Map<String, Object> findSinglePublicationRow(Class<?> eventType) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, listener_id, event_type, serialized_event, publication_date, " +
                        "completion_date, status, completion_attempts, last_resubmission_date " +
                        "FROM event_publication WHERE event_type = ?",
                eventType.getName()
        );
        assertThat(rows).hasSize(1);
        return rows.getFirst();
    }

    private record ReceivingFixture(
            UserPrincipal manager,
            UserPrincipal worker,
            UUID asnId,
            UUID receiptId,
            UUID sessionId
    ) {}
}
