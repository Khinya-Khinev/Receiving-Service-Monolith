package com.waregang.receiving_service.common.internal.events;

import net.javacrumbs.shedlock.core.LockAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class EventPublicationMaintenanceTest {

    @Mock private FailedEventPublications failedEventPublications;
    @Mock private CompletedEventPublications completedEventPublications;

    @InjectMocks private EventPublicationMaintenance maintenance;

    @BeforeEach
    void setUp() {
        LockAssert.TestHelper.makeAllAssertsPass(true);
    }

    @AfterEach
    void tearDown() {
        LockAssert.TestHelper.makeAllAssertsPass(false);
    }

    @Test
    void resubmitFailed_whenLocked_resubmitsWithConfiguredBatchAndMinAge() {
        maintenance.resubmitFailed();

        ArgumentCaptor<ResubmissionOptions> optionsCaptor = ArgumentCaptor.forClass(ResubmissionOptions.class);
        verify(failedEventPublications).resubmit(optionsCaptor.capture());

        ResubmissionOptions options = optionsCaptor.getValue();
        assertThat(options.getMaxInFlight()).isEqualTo(50);
        assertThat(options.getMinAge()).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    void cleanCompleted_whenLocked_deletesPublicationsOlderThanSevenDays() {
        maintenance.cleanCompleted();

        verify(completedEventPublications).deletePublicationsOlderThan(Duration.ofDays(7));
    }
}
