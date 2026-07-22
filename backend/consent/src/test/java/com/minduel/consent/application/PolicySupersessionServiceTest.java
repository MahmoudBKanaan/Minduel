package com.minduel.consent.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import com.minduel.consent.domain.PolicyType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class PolicySupersessionServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-21T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "d".repeat(64);

    private InMemoryPolicies policies;
    private InMemoryConsents consents;
    private PolicySupersessionService service;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        policies = new InMemoryPolicies();
        consents = new InMemoryConsents();
        service = new PolicySupersessionService(policies, consents, CLOCK);
        accountId = UUID.randomUUID();
        for (PolicyType type : PolicyType.mandatoryTypes()) {
            PolicyDocument doc = publish(type.name(), "1.0");
            accept(type, doc);
        }
    }

    @Test
    void noReacceptanceWhenMandatoryVersionsAccepted() {
        assertFalse(service.requiresReacceptanceBeforeLiveQueue(accountId));
        assertTrue(service.pendingMandatoryReacceptance(accountId, NOW).isEmpty());
    }

    @Test
    void materialMandatoryChangeRequiresReacceptanceBeforeQueue() {
        PolicyDocument termsV2 = publish("TERMS", "2.0");
        service.markMaterialMandatoryChange(termsV2);

        assertTrue(service.requiresReacceptanceBeforeLiveQueue(accountId, NOW));
        Set<PolicyType> pending = service.pendingMandatoryReacceptance(accountId, NOW);
        assertEquals(Set.of(PolicyType.TERMS), pending);

        accept(PolicyType.TERMS, termsV2);
        assertFalse(service.requiresReacceptanceBeforeLiveQueue(accountId, NOW));
        assertTrue(service.pendingMandatoryReacceptance(accountId, NOW).isEmpty());
    }

    @Test
    void rejectsMaterialMarkOnOptionalPolicy() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.markMaterialMandatoryChange(PolicyType.MARKETING, "1.0", NOW));
    }

    @Test
    void withdrawnMandatoryRequiresReacceptance() {
        consents.record(new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                "PRIVACY",
                Optional.of(policies.findByTypeAndVersion("PRIVACY", "1.0")
                        .orElseThrow()
                        .id()),
                "WITHDRAW",
                "en",
                NOW,
                "API",
                "{}"));
        assertTrue(service.requiresReacceptanceBeforeLiveQueue(accountId));
        assertTrue(service.pendingMandatoryReacceptance(accountId, NOW).contains(PolicyType.PRIVACY));
    }

    private void accept(PolicyType type, PolicyDocument doc) {
        consents.record(new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                type.name(),
                Optional.of(doc.id()),
                "ACCEPT",
                "en",
                NOW.minusSeconds(5),
                "API",
                "{}"));
    }

    private PolicyDocument publish(String type, String version) {
        Optional<PolicyDocument> existing = policies.findByTypeAndVersion(type, version);
        if (existing.isPresent()) {
            return existing.get();
        }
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
        policies.publish(draft.id(), NOW.minusSeconds(90), NOW.minusSeconds(30));
        return policies.findByTypeAndVersion(type, version).orElseThrow();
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
}
