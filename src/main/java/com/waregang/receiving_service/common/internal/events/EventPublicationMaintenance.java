package com.waregang.receiving_service.common.internal.events;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@RequiredArgsConstructor

@Component
class EventPublicationMaintenance {

    private final FailedEventPublications failed;
    private final CompletedEventPublications completed;

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    @SchedulerLock(name = "resubmitFailedEvents", lockAtMostFor = "5m", lockAtLeastFor = "20s")
    public void resubmitFailed() {
        LockAssert.assertLocked();
        failed.resubmit(ResubmissionOptions.defaults()
                .withMaxInFlight(50)
                .withMinAge(Duration.ofMinutes(1)));
    }

    @Scheduled(cron = "0 0 3 * * *")
    @SchedulerLock(name = "cleanCompletedEvents", lockAtMostFor = "30m", lockAtLeastFor = "1m")
    public void cleanCompleted() {
        LockAssert.assertLocked();
        completed.deletePublicationsOlderThan(Duration.ofDays(7));
    }

}