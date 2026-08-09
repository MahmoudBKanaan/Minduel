package com.minduel.config;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.minduel.progression.application.ExperienceUpdatedPublisher;
import com.minduel.progression.application.ExperienceUpdatedPublisher.ExperienceUpdatedNotification;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronizationManager;

final class ProgressionEventRuntimeConfigTest {
    private final ApplicationEventPublisher events = org.mockito.Mockito.mock(ApplicationEventPublisher.class);
    private final ExperienceUpdatedPublisher publisher =
            new ProgressionEventRuntimeConfig().experienceUpdatedPublisher(events);

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void publishesImmediatelyWithoutTransactionSynchronization() {
        ExperienceUpdatedNotification notification = notification();
        publisher.publishAfterCommit(notification);
        verify(events).publishEvent(notification);
    }

    @Test
    void publishesOnlyAfterCommitWhenSynchronizationIsActive() {
        ExperienceUpdatedNotification notification = notification();
        TransactionSynchronizationManager.initSynchronization();

        publisher.publishAfterCommit(notification);
        verify(events, never()).publishEvent(notification);

        TransactionSynchronizationManager.getSynchronizations()
                .forEach(synchronization -> synchronization.afterCommit());
        verify(events).publishEvent(notification);
    }

    private static ExperienceUpdatedNotification notification() {
        return new ExperienceUpdatedNotification(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                BigDecimal.ZERO,
                BigDecimal.ONE,
                BigDecimal.ONE,
                "progression.title.starter",
                "local-v1");
    }
}
