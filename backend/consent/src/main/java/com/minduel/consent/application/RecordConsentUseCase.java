package com.minduel.consent.application;

import com.minduel.consent.application.port.ConsentChangedEventPort;
import com.minduel.consent.application.port.ConsentChangedEventPort.ConsentChangedEvent;
import com.minduel.consent.application.port.ConsentIdempotencyPort;
import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import com.minduel.consent.domain.PolicyType;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates policy version, decision, actor and current publication state; appends an immutable
 * consent record and publishes a consent-changed event (KB consent evidence).
 */
@Service
public class RecordConsentUseCase {
    public static final String OPERATION = "consent.record";

    private final PolicyDocumentRepository policies;
    private final ConsentRecordRepository consents;
    private final ConsentChangedEventPort events;
    private final ConsentIdempotencyPort idempotency;
    private final PolicySupersessionService supersession;
    private final Clock clock;
    /** Serialises concurrent duplicate acceptance/withdrawal for the same idempotency key. */
    private final ConcurrentHashMap<String, Object> idempotencyLocks = new ConcurrentHashMap<>();

    public RecordConsentUseCase(
            PolicyDocumentRepository policies,
            ConsentRecordRepository consents,
            ConsentChangedEventPort events,
            ConsentIdempotencyPort idempotency,
            PolicySupersessionService supersession,
            Clock clock) {
        this.policies = Objects.requireNonNull(policies, "policies");
        this.consents = Objects.requireNonNull(consents, "consents");
        this.events = Objects.requireNonNull(events, "events");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.supersession = Objects.requireNonNull(supersession, "supersession");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public RecordConsentResult record(RecordConsentCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Consent command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        RecordConsentResult result = recordOwned(command, actorContext);
        if (result == null
                || result.consentId() == null
                || result.consentType() == null
                || !result.consentType().equals(command.consentType())
                || result.decision() != command.decision()
                || result.effectiveAt() == null) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public RecordConsentResult recordOwned(RecordConsentCommand command, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        Object lock = idempotencyLocks.computeIfAbsent(
                accountId + ":" + OPERATION + ":" + command.idempotencyKey(), k -> new Object());
        synchronized (lock) {
            return recordOwnedSerialised(command, actorContext, accountId);
        }
    }

    private RecordConsentResult recordOwnedSerialised(
            RecordConsentCommand command, ActorContext actorContext, UUID accountId) {
        Instant now = clock.instant();

        Optional<RecordConsentResult> replay =
                idempotency.find(accountId, OPERATION, command.idempotencyKey());
        if (replay.isPresent()) {
            RecordConsentResult prior = replay.get();
            if (!prior.consentType().equals(command.consentType()) || prior.decision() != command.decision()) {
                throw new StateConflictException();
            }
            return prior;
        }

        final PolicyType policyType;
        try {
            policyType = PolicyType.parse(command.consentType());
        } catch (IllegalArgumentException ex) {
            throw new ObjectForbiddenException();
        }
        String canonicalType = policyType.name();

        PolicyDocument document = policies
                .findByTypeAndVersion(canonicalType, command.policyVersion())
                .or(() -> policies.findByTypeAndVersion(command.consentType(), command.policyVersion()))
                .orElseThrow(ObjectForbiddenException::new);

        if (!isActivePublished(document, now)) {
            throw new StateConflictException();
        }

        ConsentDecision decision = ConsentDecision.parse(command.decision().name());
        // Current-state check: policy document must match the requested type.
        if (!PolicyType.parse(document.policyType()).equals(policyType)
                && !document.policyType().equalsIgnoreCase(command.consentType())) {
            throw new StateConflictException();
        }

        UUID consentId = UUID.randomUUID();
        String evidenceJson = "{\"context\":\"" + escapeJson(command.evidenceContext()) + "\",\"source\":\"API\"}";
        ConsentRecord record = new ConsentRecord(
                consentId,
                accountId,
                canonicalType,
                Optional.of(document.id()),
                decision.name(),
                command.language().name(),
                now,
                "API",
                evidenceJson);
        ConsentRecord saved = consents.record(record);

        if (decision.isAcceptance() && policyType.isMandatory()) {
            supersession.acknowledgeAcceptance(accountId, policyType, document.version());
        }

        events.publish(new ConsentChangedEvent(
                accountId,
                saved.id(),
                saved.consentType(),
                saved.decision(),
                document.version(),
                now,
                actorContext.correlationId()));

        RecordConsentResult result = new RecordConsentResult(
                saved.id(),
                command.consentType(),
                command.decision(),
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
        idempotency.store(accountId, OPERATION, command.idempotencyKey(), result);
        return result;
    }

    private static boolean isActivePublished(PolicyDocument document, Instant now) {
        if (!"PUBLISHED".equals(document.lifecycle())) {
            return false;
        }
        if (document.publishedAt().isEmpty() || document.effectiveAt().isEmpty()) {
            return false;
        }
        return !document.effectiveAt().orElseThrow().isAfter(now);
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
