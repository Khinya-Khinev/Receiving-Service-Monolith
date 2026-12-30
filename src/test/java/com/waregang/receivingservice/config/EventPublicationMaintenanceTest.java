package com.waregang.receivingservice.config;

import net.javacrumbs.shedlock.core.LockAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.CompletedEventPublications;
import org.springframework.modulith.events.EventPublication;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventPublicationMaintenanceTest {

    @Mock private FailedEventPublications failedEventPublications;
    @Mock private CompletedEventPublications completedEventPublications;
    @Mock private JdbcTemplate jdbcTemplate;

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
    void resubmitFailed_whenLocked_movesPoisonedToDlqAndResubmitsRetryable() {
        when(jdbcTemplate.update(anyString(), eq(EventPublicationMaintenance.MAX_COMPLETION_ATTEMPTS))).thenReturn(1);

        maintenance.resubmitFailed();

        verify(jdbcTemplate).update(anyString(), eq(EventPublicationMaintenance.MAX_COMPLETION_ATTEMPTS));
        ArgumentCaptor<ResubmissionOptions> optionsCaptor = ArgumentCaptor.forClass(ResubmissionOptions.class);
        verify(failedEventPublications).resubmit(optionsCaptor.capture());

        ResubmissionOptions options = optionsCaptor.getValue();
        assertThat(options.getMaxInFlight()).isEqualTo(50);
        assertThat(options.getMinAge()).isEqualTo(Duration.ofMinutes(1));

        EventPublication retryable = mock(EventPublication.class);
        when(retryable.getCompletionAttempts()).thenReturn(EventPublicationMaintenance.MAX_COMPLETION_ATTEMPTS - 1);
        EventPublication poisoned = mock(EventPublication.class);
        when(poisoned.getCompletionAttempts()).thenReturn(EventPublicationMaintenance.MAX_COMPLETION_ATTEMPTS);

        assertThat(options.getFilter().test(retryable)).isTrue();
        assertThat(options.getFilter().test(poisoned)).isFalse();
    }

    @Test
    void cleanCompleted_whenLocked_deletesPublicationsOlderThanSevenDays() {
        maintenance.cleanCompleted();

        verify(completedEventPublications).deletePublicationsOlderThan(Duration.ofDays(7));
    }
}
