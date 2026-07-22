package com.minduel.consent.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Consent decision values stored on immutable {@link ConsentRecord} rows (KB consent evidence).
 *
 * <p>History is append-only: ACCEPT and WITHDRAW are never updated in place. Effective state for a
 * consent type is the latest recorded decision.
 */
public enum ConsentDecision {
    ACCEPT,
    WITHDRAW;

    public boolean isAcceptance() {
        return this == ACCEPT;
    }

    public boolean isWithdrawal() {
        return this == WITHDRAW;
    }

    public static ConsentDecision parse(String raw) {
        Objects.requireNonNull(raw, "decision");
        try {
            return ConsentDecision.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("decision must be ACCEPT or WITHDRAW", ex);
        }
    }

    public static Optional<ConsentDecision> tryParse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(parse(raw));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    /**
     * Immutable effective consent snapshot derived from the latest append-only {@link
     * ConsentRecord} for a policy type. Does not mutate history.
     */
    public record Effective(
            UUID consentRecordId,
            UUID accountId,
            PolicyType policyType,
            ConsentDecision decision,
            Instant effectiveAt) {
        public Effective {
            Objects.requireNonNull(consentRecordId, "consentRecordId");
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(policyType, "policyType");
            Objects.requireNonNull(decision, "decision");
            Objects.requireNonNull(effectiveAt, "effectiveAt");
        }

        public static Effective fromRecord(ConsentRecord record) {
            Objects.requireNonNull(record, "record");
            return new Effective(
                    record.id(),
                    record.accountId(),
                    PolicyType.parse(record.consentType()),
                    ConsentDecision.parse(record.decision()),
                    record.recordedAt());
        }

        public boolean isAccepted() {
            return decision.isAcceptance();
        }

        public boolean isWithdrawn() {
            return decision.isWithdrawal();
        }
    }
}
