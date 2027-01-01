package com.waregang.receivingservice.idempotency.internal.infrastructure;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyCleanupJob {

    static final Duration RETENTION = Duration.ofHours(24);

    private final IdempotencyKeysRepository idempotencyKeys;

    @Scheduled(cron = "0 30 3 * * *")
    @SchedulerLock(name = "cleanIdempotencyKeys", lockAtMostFor = "30m", lockAtLeastFor = "1m")
    public void cleanExpiredKeys() {
        LockAssert.assertLocked();
        int deleted = idempotencyKeys.deleteOlderThan(RETENTION);
        if (deleted > 0) {
            log.info("Deleted {} expired idempotency key(s) older than {}", deleted, RETENTION);
        }
    }
}
