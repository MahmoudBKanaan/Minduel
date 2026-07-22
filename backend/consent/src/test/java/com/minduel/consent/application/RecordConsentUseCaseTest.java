package com.minduel.consent.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.application.port.ConsentChangedEventPort;
import com.minduel.consent.application.port.ConsentChangedEventPort.ConsentChangedEvent;
import com.minduel.consent.application.port.ConsentIdempotencyPort;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class RecordConsentUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c50");
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "b".repeat(64);

    private InMemoryPolicies policies;
    private InMemoryConsents consents;
    private RecordingEvents events;
    private InMemoryIdempotency idempotency;
    private PolicySupersessionService supersession;
    private RecordConsentUseCase useCase;
    private UUID accountId;
    private PolicyDocument analyticsDoc;

    @BeforeEach
    void setUp() {
        policies = new InMemoryPolicies();
        consents = new InMemoryConsents();
        events = new RecordingEvents();
        idempotency = new InMemoryIdempotency();
        supersession = new PolicySupersessionService(policies, consents, CLOCK);
        useCase = new RecordConsentUseCase(policies, consents, events, idempotency, supersession, CLOCK);
        accountId = UUID.randomUUID();
        analyticsDoc = publish("OPTIONAL_ANALYTICS", "1.0");
    }

    @Test
    void rejectsMissingAuthenticatedOwner() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.record(validCommand(), new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1")));
    }

    @Test
    void appendsImmutableRecordAndPublishesConsentChangedEvent() {
        RecordConsentResult result = useCase.record(validCommand(), authenticatedActor());
        assertEquals("OPTIONAL_ANALYTICS", result.consentType());
        assertEquals(RecordConsentCommand.Decision.ACCEPT, result.decision());
        assertEquals(1, consents.rows.size());
        assertEquals(
                analyticsDoc.id(), consents.rows.getFirst().policyDocumentId().orElseThrow());
        assertEquals(1, events.published.size());
        ConsentChangedEvent event = events.published.getFirst();
        assertEquals(accountId, event.accountId());
        assertEquals(result.consentId(), event.consentRecordId());
        assertEquals("ACCEPT", event.decision());
        assertEquals("1.0", event.policyVersion());
        assertEquals(CORRELATION_ID, event.correlationId());
    }

    @Test
    void rejectsUnknownOrUnpublishedPolicyVersion() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.record(
                        new RecordConsentCommand(
                                "OPTIONAL_ANALYTICS",
                                "9.9",
                                RecordConsentCommand.Decision.ACCEPT,
                                RecordConsentCommand.Language.en,
                                "settings/privacy",
                                "record-consent-key-02"),
                        authenticatedActor()));

        PolicyDocument draft = new PolicyDocument(
                UUID.randomUUID(),
                "MARKETING",
                "1.0",
                "DRAFT",
                Optional.empty(),
                Optional.empty(),
                HASH,
                UUID.randomUUID(),
                Optional.empty());
        policies.createDraft(draft);
        assertThrows(
                StateConflictException.class,
                () -> useCase.record(
                        new RecordConsentCommand(
                                "MARKETING",
                                "1.0",
                                RecordConsentCommand.Decision.ACCEPT,
                                RecordConsentCommand.Language.en,
                                "settings/privacy",
                                "record-consent-key-03"),
                        authenticatedActor()));
    }

    @Test
    void replaysIdempotentResultWithoutSecondEvent() {
        RecordConsentResult first = useCase.record(validCommand(), authenticatedActor());
        RecordConsentResult second = useCase.record(validCommand(), authenticatedActor());
        assertEquals(first.consentId(), second.consentId());
        assertEquals(1, consents.rows.size());
        assertEquals(1, events.published.size());
    }

    @Test
    void validatesIdempotencyKeyAtCommandBoundary() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RecordConsentCommand(
                        "OPTIONAL_ANALYTICS",
                        "1.0",
                        RecordConsentCommand.Decision.ACCEPT,
                        RecordConsentCommand.Language.en,
                        "settings/privacy",
                        "short"));
    }

    @Test
    void recordsWithdrawalAndEmitsEvent() {
        useCase.record(validCommand(), authenticatedActor());
        RecordConsentResult withdrawn = useCase.record(
                new RecordConsentCommand(
                        "OPTIONAL_ANALYTICS",
                        "1.0",
                        RecordConsentCommand.Decision.WITHDRAW,
                        RecordConsentCommand.Language.en,
                        "settings/privacy",
                        "record-consent-key-withdraw"),
                authenticatedActor());
        assertEquals(RecordConsentCommand.Decision.WITHDRAW, withdrawn.decision());
        assertEquals(2, consents.rows.size());
        assertEquals(2, events.published.size());
        assertTrue(consents.findLatest(accountId, "OPTIONAL_ANALYTICS")
                .orElseThrow()
                .consentDecision()
                .isWithdrawal());
    }

    private RecordConsentCommand validCommand() {
        return new RecordConsentCommand(
                "OPTIONAL_ANALYTICS",
                "1.0",
                RecordConsentCommand.Decision.ACCEPT,
                RecordConsentCommand.Language.en,
                "settings/privacy",
                "record-consent-key-01");
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    private PolicyDocument publish(String type, String version) {
        UUID creator = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        PolicyDocument draft = new PolicyDocument(
                UUID.randomUUID(),
                type,
                version,
                "DRAFT",
                Optional.empty(),
                Optional.empty(),
                HASH,
                creator,
                Optional.empty());
        policies.createDraft(draft);
        policies.approve(draft.id(), approver);
        policies.publish(draft.id(), NOW.minusSeconds(60), NOW.minusSeconds(30));
        return policies.findByTypeAndVersion(type, version).orElseThrow();
    }

    static final class InMemoryPolicies implements PolicyDocumentRepository {
        final Map<UUID, PolicyDocument> byId = new ConcurrentHashMap<>();

        @Override
        public PolicyDocument createDraft(PolicyDocument document) {
            byId.put(document.id(), document);
            return document;
        }

        @Override
        public Optional<PolicyDocument> findByTypeAndVersion(String policyType, String version) {
            return byId.values().stream()
                    .filter(d ->
                            d.policyType().equals(policyType) && d.version().equals(version))
                    .findFirst();
        }

        @Override
        public List<PolicyDocument> findEffectivePublishedAt(Instant at) {
            return byId.values().stream()
                    .filter(d -> "PUBLISHED".equals(d.lifecycle()))
                    .filter(d -> d.effectiveAt().map(e -> !e.isAfter(at)).orElse(false))
                    .sorted(Comparator.comparing(
                                    (PolicyDocument d) -> d.effectiveAt().orElse(Instant.EPOCH))
                            .reversed())
                    .toList();
        }

        @Override
        public boolean approve(UUID documentId, UUID approverId) {
            PolicyDocument d = byId.get(documentId);
            if (d == null) {
                return false;
            }
            byId.put(
                    documentId,
                    new PolicyDocument(
                            d.id(),
                            d.policyType(),
                            d.version(),
                            "APPROVED",
                            d.publishedAt(),
                            d.effectiveAt(),
                            d.contentHash(),
                            d.createdBy(),
                            Optional.of(approverId)));
            return true;
        }

        @Override
        public boolean publish(UUID documentId, Instant publishedAt, Instant effectiveAt) {
            PolicyDocument d = byId.get(documentId);
            if (d == null) {
                return false;
            }
            byId.put(
                    documentId,
                    new PolicyDocument(
                            d.id(),
                            d.policyType(),
                            d.version(),
                            "PUBLISHED",
                            Optional.of(publishedAt),
                            Optional.of(effectiveAt),
                            d.contentHash(),
                            d.createdBy(),
                            d.approvedBy()));
            return true;
        }
    }

    static final class InMemoryConsents implements ConsentRecordRepository {
        final List<ConsentRecord> rows = new ArrayList<>();

        @Override
        public ConsentRecord record(ConsentRecord consent) {
            rows.add(consent);
            return consent;
        }

        @Override
        public Optional<ConsentRecord> findLatest(UUID accountId, String consentType) {
            return rows.stream()
                    .filter(r ->
                            r.accountId().equals(accountId) && r.consentType().equals(consentType))
                    .reduce((a, b) -> b);
        }

        @Override
        public List<ConsentRecord> findHistory(UUID accountId, String consentType) {
            return rows.stream()
                    .filter(r ->
                            r.accountId().equals(accountId) && r.consentType().equals(consentType))
                    .toList();
        }
    }

    static final class RecordingEvents implements ConsentChangedEventPort {
        final List<ConsentChangedEvent> published = new ArrayList<>();

        @Override
        public void publish(ConsentChangedEvent event) {
            published.add(event);
        }
    }

    static final class InMemoryIdempotency implements ConsentIdempotencyPort {
        final Map<String, RecordConsentResult> store = new ConcurrentHashMap<>();

        @Override
        public Optional<RecordConsentResult> find(UUID accountId, String operation, String idempotencyKey) {
            return Optional.ofNullable(store.get(accountId + ":" + operation + ":" + idempotencyKey));
        }

        @Override
        public void store(UUID accountId, String operation, String idempotencyKey, RecordConsentResult result) {
            store.put(accountId + ":" + operation + ":" + idempotencyKey, result);
        }
    }
}
