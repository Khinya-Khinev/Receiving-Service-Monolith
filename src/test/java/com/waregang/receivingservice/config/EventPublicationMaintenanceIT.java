package com.waregang.receivingservice.config;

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
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class EventPublicationMaintenanceIT extends BaseIT {

    private static final String WAREHOUSE_ID = "WH-001";
    private static final String GATE_NUMBER = "GATE-01";
    private static final Duration EVENT_WAIT_TIMEOUT = Duration.ofSeconds(5);

    @Autowired private EventPublicationMaintenance eventPublicationMaintenance;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AsnCommandService asnCommandService;
    @Autowired private GoodsReceiptCommandService goodsReceiptCommandService;
    @Autowired private ReceivingProcessCommandService receivingProcessCommandService;

    @MockitoBean private DiscrepanciesReportPort discrepanciesReportPort;
    @MockitoBean private ExternalInventoryPutAwayPort inventoryPutAwayPort;
    @MockitoBean private SecurityContextRepository securityContextRepository;

    @BeforeEach
    void cleanOutboxAndLockTables() {
        jdbcTemplate.execute("TRUNCATE TABLE event_publication, event_publication_dlq");
        jdbcTemplate.execute("UPDATE shedlock SET lock_until = TIMESTAMP '1970-01-01 00:00:00'");
    }

    @Test
    void resubmitFailed_failedPublicationOlderThanMinAge_acquiresShedLockAndCompletesPublication() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 7L);
        receivingProcessCommandService.completeWorkerSession(fixture.worker());
        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        doThrow(new IllegalStateException("downstream unavailable"))
                .doNothing()
                .when(discrepanciesReportPort)
                .sendReport(any());

        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(fixture.receiptId(), fixture.manager().id(), fixture.manager().warehouseId()));
        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "FAILED");

        OffsetDateTime agedPublicationDate = OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(2);
        jdbcTemplate.update(
                "UPDATE event_publication SET publication_date = ? WHERE event_type = ?",
                agedPublicationDate,
                ClosedGoodsReceiptEvent.class.getName()
        );

        eventPublicationMaintenance.resubmitFailed();

        assertShedLockRecorded("resubmitFailedEvents");
        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "COMPLETED");
        verify(discrepanciesReportPort, times(2)).sendReport(any());
    }

    @Test
    void resubmitFailed_failedPublicationNewerThanMinAge_skipsResubmission() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 7L);
        receivingProcessCommandService.completeWorkerSession(fixture.worker());
        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        doThrow(new IllegalStateException("downstream unavailable"))
                .doNothing()
                .when(discrepanciesReportPort)
                .sendReport(any());

        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(fixture.receiptId(), fixture.manager().id(), fixture.manager().warehouseId()));
        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "FAILED");

        eventPublicationMaintenance.resubmitFailed();

        assertShedLockRecorded("resubmitFailedEvents");
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, completion_attempts FROM event_publication WHERE event_type = ?",
                ClosedGoodsReceiptEvent.class.getName()
        );
        assertThat(row)
                .containsEntry("status", "FAILED")
                .containsEntry("completion_attempts", 1);
        verify(discrepanciesReportPort, times(1)).sendReport(any());
    }

    @Test
    void resubmitFailed_poisonedPublicationAtMaxAttempts_movesRowToDlqAndRemovesFromOutbox() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 7L);
        receivingProcessCommandService.completeWorkerSession(fixture.worker());
        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        doThrow(new IllegalStateException("permanent failure"))
                .when(discrepanciesReportPort)
                .sendReport(any());

        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(fixture.receiptId(), fixture.manager().id(), fixture.manager().warehouseId()));
        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "FAILED");

        Map<String, Object> original = jdbcTemplate.queryForMap(
                "SELECT id, event_type, listener_id, serialized_event FROM event_publication WHERE event_type = ?",
                ClosedGoodsReceiptEvent.class.getName()
        );
        jdbcTemplate.update(
                "UPDATE event_publication SET completion_attempts = ? WHERE id = ?",
                EventPublicationMaintenance.MAX_COMPLETION_ATTEMPTS,
                original.get("id")
        );

        eventPublicationMaintenance.resubmitFailed();

        assertThat(jdbcTemplate.queryForList(
                "SELECT id FROM event_publication WHERE id = ?",
                original.get("id")
        )).isEmpty();

        Map<String, Object> dlqRow = jdbcTemplate.queryForMap(
                "SELECT id, event_type, listener_id, payload, moved_at FROM event_publication_dlq WHERE id = ?",
                original.get("id")
        );
        assertThat(dlqRow)
                .containsEntry("id", original.get("id"))
                .containsEntry("event_type", original.get("event_type"))
                .containsEntry("listener_id", original.get("listener_id"))
                .containsEntry("payload", original.get("serialized_event"));
        assertThat(dlqRow.get("moved_at")).isNotNull();
        verify(discrepanciesReportPort, times(1)).sendReport(any());
    }

    @Test
    void cleanCompleted_publicationsOlderThanSevenDays_deletesOnlyExpiredPublicationsAndAcquiresShedLock() {
        ReceivingFixture fixture = startReceivingAndScan(10L, 7L);
        receivingProcessCommandService.completeWorkerSession(fixture.worker());
        awaitPublicationStatus(WorkerSessionClosedEvent.class, "COMPLETED");

        goodsReceiptCommandService.closeReceiving(
                new CloseReceivingCommand(fixture.receiptId(), fixture.manager().id(), fixture.manager().warehouseId()));
        awaitPublicationStatus(ClosedGoodsReceiptEvent.class, "COMPLETED");

        OffsetDateTime eightDaysAgo = OffsetDateTime.now(ZoneOffset.UTC).minusDays(8);
        jdbcTemplate.update(
                "UPDATE event_publication SET publication_date = ?, completion_date = ? WHERE event_type = ?",
                eightDaysAgo,
                eightDaysAgo,
                WorkerSessionClosedEvent.class.getName()
        );

        eventPublicationMaintenance.cleanCompleted();

        assertShedLockRecorded("cleanCompletedEvents");
        List<String> remainingEventTypes = jdbcTemplate.queryForList(
                "SELECT event_type FROM event_publication",
                String.class
        );
        assertThat(remainingEventTypes).containsExactly(ClosedGoodsReceiptEvent.class.getName());
    }

    private ReceivingFixture startReceivingAndScan(long expectedQty, long scannedQty) {
        UserPrincipal manager = UserPrincipalMother.manager(WAREHOUSE_ID);
        UserPrincipal worker = UserPrincipalMother.worker(WAREHOUSE_ID);
        String uniqueSuffix = UUID.randomUUID().toString().substring(0, 8);
        String asnNumber = "ASN-" + uniqueSuffix;
        String lpn = "LPN-" + uniqueSuffix;
        String sku = "SKU-" + uniqueSuffix;

        asnCommandService.createAsn(new CreateAsnRequest(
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

        receivingProcessCommandService.joinReceiving(new JoinReceivingCommand(worker, receiptId));
        receivingProcessCommandService.scanHandlingUnit(new ScanHandlingUnitCommand(lpn, worker));
        receivingProcessCommandService.scanContent(new ScanContentCommand(sku, scannedQty, worker));

        return new ReceivingFixture(manager, worker, receiptId);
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

    private void assertShedLockRecorded(String lockName) {
        List<Map<String, Object>> locks = jdbcTemplate.queryForList(
                "SELECT name, lock_until, locked_at, locked_by FROM shedlock WHERE name = ?",
                lockName
        );
        assertThat(locks).hasSize(1);
        assertThat(locks.getFirst().get("lock_until")).isNotNull();
        assertThat(locks.getFirst().get("locked_at")).isNotNull();
        assertThat(locks.getFirst().get("locked_by")).isNotNull();
    }

    private record ReceivingFixture(
            UserPrincipal manager,
            UserPrincipal worker,
            UUID receiptId
    ) {}
}
