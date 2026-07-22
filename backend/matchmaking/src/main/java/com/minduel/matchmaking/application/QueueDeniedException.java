package com.minduel.matchmaking.application;

import com.minduel.matchmaking.domain.QueueEligibility;
import java.util.Objects;

/**
 * Join denied by hard filters (KB §11.1). Carries a client-safe {@link QueueEligibility} reason only —
 * never peer identity or anti-abuse thresholds.
 */
public final class QueueDeniedException extends RuntimeException {
    private final QueueEligibility eligibility;

    public QueueDeniedException(QueueEligibility eligibility) {
        super(requireDenied(eligibility).publicMessage());
        this.eligibility = eligibility;
        QueueEligibility.assertSafePublicText(getMessage());
    }

    public QueueEligibility eligibility() {
        return eligibility;
    }

    public String publicReasonCode() {
        return eligibility.publicReasonCode();
    }

    private static QueueEligibility requireDenied(QueueEligibility eligibility) {
        Objects.requireNonNull(eligibility, "eligibility");
        if (eligibility.allowed()) {
            throw new IllegalArgumentException("cannot deny with ALLOWED eligibility");
        }
        return eligibility;
    }
}
