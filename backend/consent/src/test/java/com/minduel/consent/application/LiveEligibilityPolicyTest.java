package com.minduel.consent.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.application.LiveEligibilityPolicy.IneligibilityReason;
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

final class LiveEligibilityPolicyTest {
    private static final Instant NOW = Instant.parse("2026-07-21T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "c".repeat(64);

    private AtomicBoolean accountActive;
    private InMemoryAdult adult;
    private InMemoryConsents consents;
    private InMemoryPolicies policies;
    private PolicySupersessionService supersession;
    private LiveEligibilityPolicy policy;
    private UUID accountId;
    private final Map<PolicyType, PolicyDocument> mandatoryDocs = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        accountActive = new AtomicBoolean(true);
        adult = new InMemoryAdult();
        consents = new InMemoryConsents();
        policies = new InMemoryPolicies();
        supersession = new PolicySupersessionService(policies, consents, CLOCK);
        policy = new LiveEligibilityPolicy(id -> accountActive.get(), adult, consents, supersession, CLOCK);
        accountId = UUID.randomUUID();
        adult.eligible.add(accountId);
        for (PolicyType type : PolicyType.mandatoryTypes()) {
            mandatoryDocs.put(type, publish(type.name(), "1.0"));
            accept(type, "1.0");
        }
        accept(PolicyType.PROFILING, publish("PROFILING", "1.0").version());
        accept(PolicyType.MATCHING_USE, publish("MATCHING_USE", "1.0").version());
    }

    @Test
    void eligibleWhenAccountAdultMandatoryAndMatchingProfileSatisfied() {
        var result = policy.evaluate(accountId);
        assertTrue(result.eligible());
        assertTrue(policy.isEligible(accountId));
        assertTrue(result.reason().isEmpty());
    }

    @Test
    void rejectsInactiveAccount() {
        accountActive.set(false);
        assertEquals(
                IneligibilityReason.ACCOUNT_NOT_ACTIVE,
                policy.evaluate(accountId).reason().orElseThrow());
    }

    @Test
    void rejectsWhenAdultGateFails() {
        adult.eligible.remove(accountId);
        assertEquals(
                IneligibilityReason.ADULT_NOT_ELIGIBLE,
                policy.evaluate(accountId).reason().orElseThrow());
    }

    @Test
    void rejectsWhenMandatoryPolicyRequiresReacceptance() {
        PolicyDocument termsV2 = publish("TERMS", "2.0");
        supersession.markMaterialMandatoryChange(termsV2);
        var result = policy.evaluate(accountId);
        assertFalse(result.eligible());
        assertEquals(
                IneligibilityReason.MANDATORY_POLICY_REACCEPTANCE_REQUIRED,
                result.reason().orElseThrow());
        assertTrue(result.pendingMandatoryPolicies().contains(PolicyType.TERMS));
    }

    @Test
    void rejectsMissingProfilingOrMatchingUse() {
        consents.rows.removeIf(r -> r.consentType().equals("PROFILING"));
        assertEquals(
                IneligibilityReason.PROFILING_CONSENT_REQUIRED,
                policy.evaluate(accountId).reason().orElseThrow());

        accept(PolicyType.PROFILING, "1.0");
        consents.rows.removeIf(r -> r.consentType().equals("MATCHING_USE"));
        assertEquals(
                IneligibilityReason.MATCHING_USE_CONSENT_REQUIRED,
                policy.evaluate(accountId).reason().orElseThrow());
    }

    @Test
    void rejectsWithdrawnMatchingUse() {
        consents.record(new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                "MATCHING_USE",
                Optional.of(policies.findByTypeAndVersion("MATCHING_USE", "1.0")
                        .orElseThrow()
                        .id()),
                "WITHDRAW",
                "en",
                NOW,
                "API",
                "{}"));
        assertEquals(
                IneligibilityReason.MATCHING_USE_CONSENT_REQUIRED,
                policy.evaluate(accountId).reason().orElseThrow());
    }

    private void accept(PolicyType type, String version) {
        PolicyDocument doc =
                policies.findByTypeAndVersion(type.name(), version).orElseGet(() -> publish(type.name(), version));
        consents.record(new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                type.name(),
                Optional.of(doc.id()),
                "ACCEPT",
                "en",
                NOW.minusSeconds(10),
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
        policies.publish(draft.id(), NOW.minusSeconds(120), NOW.minusSeconds(60));
        return policies.findByTypeAndVersion(type, version).orElseThrow();
    }

    static final class InMemoryAdult implements AdultEligibilityRepository {
        final Set<UUID> eligible = new HashSet<>();

        @Override
        public AdultEligibility establish(AdultEligibility eligibility) {
            if (eligibility.eligible()) {
                eligible.add(eligibility.accountId());
            }
            return eligibility;
        }

        @Override
        public Optional<AdultEligibility> findByAccountId(UUID accountId) {
            if (!eligible.contains(accountId)) {
                return Optional.empty();
            }
            return Optional.of(new AdultEligibility(
                    accountId, true, "SELF_ATTESTATION", NOW.minusSeconds(1000), Optional.empty(), Optional.empty()));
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
