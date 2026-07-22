package com.minduel.consent;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.consent.application.ConsentGuard;
import com.minduel.consent.application.LiveEligibilityPolicy;
import com.minduel.consent.application.LiveEntryConsentGate;
import com.minduel.consent.application.ObjectForbiddenException;
import com.minduel.consent.application.PolicySupersessionService;
import com.minduel.consent.domain.AdultEligibility;
import com.minduel.consent.domain.AdultEligibilityRepository;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies live queues (and media) are unreachable without valid adult and policy state (KB FR-003).
 * Does not execute the full matchmaking module — enforces the consent gate contract.
 */
final class LiveQueueConsentGateIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-07-23T11:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "5".repeat(64);

    private AtomicBoolean accountActive;
    private InMemoryAdult adult;
    private InMemoryConsents consents;
    private LiveEntryConsentGate gate;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        accountActive = new AtomicBoolean(true);
        adult = new InMemoryAdult();
        consents = new InMemoryConsents();
        InMemoryPolicies policies = new InMemoryPolicies();
        PolicySupersessionService supersession = new PolicySupersessionService(policies, consents, CLOCK);
        LiveEligibilityPolicy live =
                new LiveEligibilityPolicy(id -> accountActive.get(), adult, consents, supersession, CLOCK);
        ConsentGuard guard = new ConsentGuard(live, consents);
        gate = new LiveEntryConsentGate(guard);
        accountId = UUID.randomUUID();
        adult.eligible.add(accountId);
        for (PolicyType type : PolicyType.mandatoryTypes()) {
            accept(type, publish(policies, type.name(), "1.0"));
        }
        accept(PolicyType.PROFILING, publish(policies, "PROFILING", "1.0"));
        accept(PolicyType.MATCHING_USE, publish(policies, "MATCHING_USE", "1.0"));
    }

    @Test
    void liveQueuesReachableWithValidAdultAndPolicyState() {
        assertDoesNotThrow(() -> gate.beforeRandomQueueJoin(accountId));
        assertDoesNotThrow(() -> gate.beforeCompetitionQueueJoin(accountId));
        assertDoesNotThrow(() -> gate.beforeMediaGrant(accountId));
    }

    @Test
    void liveQueuesUnreachableWithoutAdultEligibility() {
        adult.eligible.remove(accountId);
        assertThrows(ObjectForbiddenException.class, () -> gate.beforeRandomQueueJoin(accountId));
        assertThrows(ObjectForbiddenException.class, () -> gate.beforeCompetitionQueueJoin(accountId));
    }

    @Test
    void liveQueuesUnreachableWithoutMandatoryPolicyAcceptance() {
        consents.rows.removeIf(r -> r.consentType().equals("TERMS"));
        assertThrows(ObjectForbiddenException.class, () -> gate.beforeRandomQueueJoin(accountId));
        assertThrows(ObjectForbiddenException.class, () -> gate.beforeCompetitionQueueJoin(accountId));
        assertThrows(ObjectForbiddenException.class, () -> gate.beforeMediaGrant(accountId));
    }

    @Test
    void liveQueuesUnreachableWhenBannedOrMatchingWithdrawn() {
        accountActive.set(false);
        assertThrows(ObjectForbiddenException.class, () -> gate.beforeRandomQueueJoin(accountId));
        accountActive.set(true);

        consents.record(new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                "MATCHING_USE",
                Optional.empty(),
                "WITHDRAW",
                "en",
                NOW,
                "API",
                "{}"));
        assertThrows(ObjectForbiddenException.class, () -> gate.beforeCompetitionQueueJoin(accountId));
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

    private static PolicyDocument publish(InMemoryPolicies policies, String type, String version) {
        Optional<PolicyDocument> existing = policies.findByTypeAndVersion(type, version);
        if (existing.isPresent()) {
            return existing.get();
        }
        PolicyDocument draft =
                PolicyDocument.draft(UUID.randomUUID(), type, version, HASH, UUID.randomUUID());
        policies.createDraft(draft);
        PolicyDocument published =
                draft.submitForReview(UUID.randomUUID()).activate(NOW.minusSeconds(90), NOW.minusSeconds(30));
        policies.byId.put(published.id(), published);
        return published;
    }

    static final class InMemoryAdult implements AdultEligibilityRepository {
        final Set<UUID> eligible = new HashSet<>();

        @Override
        public AdultEligibility establish(AdultEligibility eligibility) {
            return eligibility;
        }

        @Override
        public Optional<AdultEligibility> findByAccountId(UUID accountId) {
            return Optional.empty();
        }

        @Override
        public boolean isEligibleAt(UUID accountId, Instant at) {
            return eligible.contains(accountId);
        }

        @Override
        public boolean replaceIfNewer(AdultEligibility eligibility) {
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
                    .filter(r -> r.accountId().equals(accountId) && r.consentType().equals(consentType))
                    .reduce((a, b) -> b);
        }

        @Override
        public List<ConsentRecord> findHistory(UUID accountId, String consentType) {
            return rows.stream()
                    .filter(r -> r.accountId().equals(accountId) && r.consentType().equals(consentType))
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
                    .filter(d -> d.policyType().equals(policyType) && d.version().equals(version))
                    .findFirst();
        }

        @Override
        public List<PolicyDocument> findEffectivePublishedAt(Instant at) {
            return byId.values().stream()
                    .filter(d -> "PUBLISHED".equals(d.lifecycle()))
                    .filter(d -> d.effectiveAt().map(e -> !e.isAfter(at)).orElse(false))
                    .sorted(Comparator.comparing((PolicyDocument d) -> d.effectiveAt().orElse(Instant.EPOCH))
                            .reversed())
                    .toList();
        }

        @Override
        public boolean approve(UUID documentId, UUID approverId) {
            return true;
        }

        @Override
        public boolean publish(UUID documentId, Instant publishedAt, Instant effectiveAt) {
            return true;
        }
    }
}
