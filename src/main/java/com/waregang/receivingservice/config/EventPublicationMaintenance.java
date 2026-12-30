package com.waregang.receivingservice.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@RequiredArgsConstructor

@Component
public class EventPublicationMaintenance {

    static final int MAX_COMPLETION_ATTEMPTS = 5;

    private static final String MOVE_POISONED_TO_DLQ_SQL = """
            WITH moved AS (
                DELETE FROM event_publication
                WHERE status = 'FAILED'
                  AND completion_attempts >= ?
                RETURNING id, event_type, listener_id, serialized_event
            )
            INSERT INTO event_publication_dlq (id, event_type, listener_id, payload, moved_at)
            SELECT id, event_type, listener_id, serialized_event, now()
            FROM moved
            ON CONFLICT (id) DO NOTHING
            """;

    private final FailedEventPublications failed;
    private final CompletedEventPublications completed;
    private final JdbcTemplate jdbcTemplate;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    @SchedulerLock(name = "resubmitFailedEvents", lockAtMostFor = "5m", lockAtLeastFor = "20s")
    public void resubmitFailed() {
        LockAssert.assertLocked();
        int movedToDlq = jdbcTemplate.update(MOVE_POISONED_TO_DLQ_SQL, MAX_COMPLETION_ATTEMPTS);
        if (movedToDlq > 0) {
            log.warn("Moved {} poison-pill event publication(s) to event_publication_dlq after {} attempts",
                    movedToDlq, MAX_COMPLETION_ATTEMPTS);
        }
        failed.resubmit(ResubmissionOptions.defaults()
                .withMaxInFlight(50)
                .withMinAge(Duration.ofMinutes(1))
                .withFilter(pub -> pub.getCompletionAttempts() < MAX_COMPLETION_ATTEMPTS));
    }

    @Scheduled(cron = "0 0 3 * * *")
    @SchedulerLock(name = "cleanCompletedEvents", lockAtMostFor = "30m", lockAtLeastFor = "1m")
    public void cleanCompleted() {
        LockAssert.assertLocked();
        completed.deletePublicationsOlderThan(Duration.ofDays(7));
    }

}