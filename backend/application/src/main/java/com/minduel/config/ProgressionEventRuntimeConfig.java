package com.minduel.config;

import com.minduel.progression.application.ExperienceUpdatedPublisher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Connects committed progression changes to the application event bus. */
@Configuration(proxyBeanMethods = false)
public class ProgressionEventRuntimeConfig {

    @Bean
    ExperienceUpdatedPublisher experienceUpdatedPublisher(ApplicationEventPublisher events) {
        return notification -> {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                events.publishEvent(notification);
                return;
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    events.publishEvent(notification);
                }
            });
        };
    }
}
