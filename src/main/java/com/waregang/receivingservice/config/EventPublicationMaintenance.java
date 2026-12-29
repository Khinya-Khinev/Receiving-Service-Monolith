package com.waregang.receivingservice.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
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

    private final FailedEventPublications failed;
    private final CompletedEventPublications completed;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    @SchedulerLock(name = "resubmitFailedEvents", lockAtMostFor = "5m", lockAtLeastFor = "20s")
    public void resubmitFailed() {
        LockAssert.assertLocked();
        failed.resubmit(ResubmissionOptions.defaults()
                .withMaxInFlight(50)
                .withMinAge(Duration.ofMinutes(1))
                .withFilter(this::shouldResubmit));
    }

    boolean shouldResubmit(EventPublication publication) {
        if (publication.getCompletionAttempts() >= MAX_COMPLETION_ATTEMPTS) {
            log.warn("Skipping poison-pill event publication id={} type={} after {} attempts",
                    publication.getIdentifier(),
                    publication.getEvent().getClass().getName(),
                    publication.getCompletionAttempts());
            return false;
        }
        return true;
    }

    @Scheduled(cron = "0 0 3 * * *")
    @SchedulerLock(name = "cleanCompletedEvents", lockAtMostFor = "30m", lockAtLeastFor = "1m")
    public void cleanCompleted() {
        LockAssert.assertLocked();
        completed.deletePublicationsOlderThan(Duration.ofDays(7));
    }

}