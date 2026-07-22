package com.minduel.consent.application.port;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Publishes consent lifecycle events after an immutable consent record is appended. */
public interface ConsentChangedEventPort {
    void publish(ConsentChangedEvent event);

    record ConsentChangedEvent(
            UUID accountId,
            UUID consentRecordId,
            String consentType,
            String decision,
            String policyVersion,
            Instant effectiveAt,
            UUID correlationId) {
        public ConsentChangedEvent {
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(consentRecordId, "consentRecordId");
            Objects.requireNonNull(consentType, "consentType");
            Objects.requireNonNull(decision, "decision");
            Objects.requireNonNull(policyVersion, "policyVersion");
            Objects.requireNonNull(effectiveAt, "effectiveAt");
            Objects.requireNonNull(correlationId, "correlationId");
        }
    }
}
