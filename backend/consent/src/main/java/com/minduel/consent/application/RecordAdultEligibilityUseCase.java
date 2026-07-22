package com.minduel.consent.application;

import com.minduel.consent.domain.AdultEligibility;
import com.minduel.consent.domain.AdultEligibilityRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records adult eligibility using only the outcome, verification method/reference and expiry. Date
 * of birth is not accepted or stored unless a later approved ADR requires it (KB adult gate).
 */
@Service
public class RecordAdultEligibilityUseCase {
    public static final String OPERATION = "adult_eligibility.record";

    private final AdultEligibilityRepository eligibility;
    private final Clock clock;
    /** Principal-scoped idempotent replay for this operation. */
    private final ConcurrentHashMap<String, RecordAdultEligibilityResult> idempotency =
            new ConcurrentHashMap<>();

    public RecordAdultEligibilityUseCase(AdultEligibilityRepository eligibility, Clock clock) {
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public RecordAdultEligibilityResult record(
            RecordAdultEligibilityCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Adult eligibility command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        RecordAdultEligibilityResult result = recordOwned(command, actorContext);
        if (result == null
                || result.accountId() == null
                || !result.accountId().equals(actorContext.accountId().orElseThrow())
                || result.verificationMethod() == null
                || result.verifiedAt() == null) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public RecordAdultEligibilityResult recordOwned(
            RecordAdultEligibilityCommand command, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        String idemKey = accountId + ":" + OPERATION + ":" + command.idempotencyKey();
        RecordAdultEligibilityResult prior = idempotency.get(idemKey);
        if (prior != null) {
            if (prior.eligible() != command.eligible()
                    || !prior.verificationMethod().equals(command.verificationMethod())) {
                throw new StateConflictException();
            }
            return prior;
        }

        Instant now = clock.instant();
        if (command.expiresAt().filter(expiry -> !expiry.isAfter(now)).isPresent()) {
            throw new IllegalArgumentException("expiresAt must be after verification time");
        }

        AdultEligibility value = new AdultEligibility(
                accountId,
                command.eligible(),
                command.verificationMethod(),
                now,
                command.expiresAt(),
                command.evidenceReference());

        AdultEligibility stored;
        Optional<AdultEligibility> existing = eligibility.findByAccountId(accountId);
        if (existing.isEmpty()) {
            stored = eligibility.establish(value);
        } else if (eligibility.replaceIfNewer(value)) {
            stored = eligibility.findByAccountId(accountId).orElse(value);
        } else {
            // Existing verification is newer or equal — return current durable state without inventing DOB.
            stored = existing.get();
        }

        RecordAdultEligibilityResult result = new RecordAdultEligibilityResult(
                stored.accountId(),
                stored.eligible(),
                stored.method(),
                stored.verifiedAt(),
                stored.expiresAt(),
                stored.evidenceReference());
        idempotency.put(idemKey, result);
        return result;
    }
}
