package com.minduel.config;

import com.minduel.assessment.application.AssessmentRetentionService;
import com.minduel.assessment.application.port.AssessmentCompletionEventPort;
import com.minduel.assessment.application.port.RawResponseRetentionPort;
import com.minduel.assessment.application.port.ResearchRetentionConsentPort;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.MediaGrantPort;
import com.minduel.common.outbox.OutboxEvent;
import com.minduel.common.outbox.OutboxRepository;
import com.minduel.consent.application.port.AccountActivityPort;
import com.minduel.consent.application.port.ConsentChangedEventPort;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Cross-context adapters required by the packaged local application. */
@Configuration(proxyBeanMethods = false)
public class BoundedContextRuntimeConfig {
    @Bean
    ConsentChangedEventPort consentChangedEventPort(OutboxRepository outbox) {
        return event -> outbox.insert(OutboxEvent.create(
                "consent",
                event.accountId(),
                "consent.changed",
                1,
                Map.of(
                        "consentRecordId", event.consentRecordId().toString(),
                        "consentType", event.consentType(),
                        "decision", event.decision(),
                        "policyVersion", event.policyVersion(),
                        "correlationId", event.correlationId().toString()),
                event.effectiveAt(),
                event.effectiveAt()));
    }

    @Bean
    AccountActivityPort accountActivityPort(AccountRepository accounts) {
        return accountId -> accounts.findById(accountId)
                .map(account -> account.status() == AccountStatus.ACTIVE)
                .orElse(false);
    }

    @Bean
    AssessmentCompletionEventPort assessmentCompletionEventPort(
            OutboxRepository outbox, RawResponseRetentionPort retention, ResearchRetentionConsentPort researchConsent) {
        return event -> {
            outbox.insert(OutboxEvent.create(
                    "assessment",
                    event.accountId(),
                    "assessment.completed",
                    1,
                    Map.of(
                            "assessmentVersionId", event.assessmentVersionId().toString(),
                            "progressId", event.progressId().toString(),
                            "vectorId", event.vectorId().toString(),
                            "qualityState", event.qualityState(),
                            "matchingEligible", event.matchingEligible(),
                            "correlationId", event.correlationId().toString()),
                    event.completedAt(),
                    event.completedAt()));
            if (!researchConsent.hasApprovedResearchRetention(event.accountId())) {
                retention.schedulePurge(new RawResponseRetentionPort.RawResponsePurgeJob(
                        event.vectorId(),
                        event.accountId(),
                        event.assessmentVersionId(),
                        event.completedAt(),
                        event.completedAt().plus(AssessmentRetentionService.DEFAULT_RAW_RESPONSE_RETENTION),
                        null));
            }
        };
    }

    @Bean
    LiveKitCredentialSource liveKitCredentialSource(RuntimeProperties.LiveKit liveKit, RuntimeProperties.Turn turn) {
        return () -> new LiveKitCredentialSource.LiveKitCredentials(
                liveKit.apiKey(),
                liveKit.apiSecret(),
                liveKit.signalingUrl(),
                turn.urls().stream()
                        .map(url -> new MediaGrantPort.IceServer(List.of(url), turn.username(), turn.password()))
                        .toList());
    }
}
