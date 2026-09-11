package com.minduel.consent.application;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.consent.domain.AdultEligibility;
import com.minduel.consent.domain.AdultEligibilityRepository;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import com.minduel.consent.domain.PolicyType;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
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

final class ConsentGuardTest {
    private static final Instant NOW = Instant.parse("2026-07-22T16:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "e".repeat(64);

    private AtomicBoolean accountActive;
    private InMemoryAdult adult;
    private InMemoryConsents consents;
    private InMemoryPolicies policies;
    private ConsentGuard guard;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        accountActive = new AtomicBoolean(true);
        adult = new InMemoryAdult();
        consents = new InMemoryConsents();
        policies = new InMemoryPolicies();
        PolicySupersessionService supersession = new PolicySupersessionService(policies, consents, CLOCK);
        LiveEligibilityPolicy live =
                new LiveEligibilityPolicy(id -> accountActive.get(), adult, consents, supersession, CLOCK);
        guard = new ConsentGuard(live, consents);
        accountId = UUID.randomUUID();
        adult.eligible.add(accountId);
        for (PolicyType type : PolicyType.mandatoryTypes()) {
            accept(type, publish(type.name(), "1.0"));
        }
        accept(PolicyType.PROFILING, publish("PROFILING", "1.0"));
        accept(PolicyType.MATCHING_USE, publish("MATCHING_USE", "1.0"));
    }

    @Test
    void documentsAndAnnotatesAllCallSites() throws Exception {
        assertEquals(
                EnumSet.of(
                        ConsentGuard.Operation.RANDOM_QUEUE,
                        ConsentGuard.Operation.COMPETITION_QUEUE,
                        ConsentGuard.Operation.MEDIA_GRANT,
                        ConsentGuard.Operation.ASSESSMENT_COMPLETION,
                        ConsentGuard.Operation.OPTIONAL_ANALYTICS),
                EnumSet.copyOf(Arrays.asList(ConsentGuard.documentedCallSites())));

        assertAnnotated("requireRandomQueue", ConsentGuard.Operation.RANDOM_QUEUE);
        assertAnnotated("requireCompetitionQueue", ConsentGuard.Operation.COMPETITION_QUEUE);
        assertAnnotated("requireMediaGrant", ConsentGuard.Operation.MEDIA_GRANT);
        assertAnnotated("requireAssessmentCompletion", ConsentGuard.Operation.ASSESSMENT_COMPLETION);
        assertAnnotated("requireOptionalAnalytics", ConsentGuard.Operation.OPTIONAL_ANALYTICS);
    }

    @Test
    void allowsLiveOperationsWhenFullyEligible() {
        assertDoesNotThrow(() -> guard.requireRandomQueue(accountId));
        assertDoesNotThrow(() -> guard.requireCompetitionQueue(accountId));
        assertDoesNotThrow(() -> guard.requireMediaGrant(accountId));
        assertDoesNotThrow(() -> guard.require(accountId, ConsentGuard.Operation.RANDOM_QUEUE));
    }

    @Test
    void blocksQueueAndMediaWhenBannedOrUnderageOrMissingPolicy() {
        accountActive.set(false); // banned / not active
        assertThrows(ObjectForbiddenException.class, () -> guard.requireRandomQueue(accountId));
        accountActive.set(true);

        adult.eligible.remove(accountId); // underage / adult gate fail
        assertThrows(ObjectForbiddenException.class, () -> guard.requireCompetitionQueue(accountId));
        adult.eligible.add(accountId);

        consents.rows.removeIf(r -> r.consentType().equals("TERMS"));
        assertThrows(ObjectForbiddenException.class, () -> guard.requireMediaGrant(accountId));
    }

    @Test
    void assessmentRequiresProfilingAndMatchingUse() {
        consents.rows.removeIf(r -> r.consentType().equals("MATCHING_USE"));
        assertThrows(ObjectForbiddenException.class, () -> guard.requireAssessmentCompletion(accountId));

        accept(PolicyType.MATCHING_USE, publish("MATCHING_USE", "1.0"));
        consents.rows.removeIf(r -> r.consentType().equals("PROFILING"));
        assertThrows(ObjectForbiddenException.class, () -> guard.requireAssessmentCompletion(accountId));
    }

    @Test
    void optionalAnalyticsRequiresAccept() {
        assertThrows(ObjectForbiddenException.class, () -> guard.requireOptionalAnalytics(accountId));
        accept(PolicyType.OPTIONAL_ANALYTICS, publish("OPTIONAL_ANALYTICS", "1.0"));
        assertDoesNotThrow(() -> guard.requireOptionalAnalytics(accountId));
        consents.record(new ConsentRecord(
                UUID.randomUUID(),
                accountId,
                "OPTIONAL_ANALYTICS",
                Optional.of(policies.findByTypeAndVersion("OPTIONAL_ANALYTICS", "1.0")
                        .orElseThrow()
                        .id()),
                "WITHDRAW",
                "en",
                NOW,
                "API",
                "{}"));
        assertThrows(ObjectForbiddenException.class, () -> guard.requireOptionalAnalytics(accountId));
    }

    private void assertAnnotated(String methodName, ConsentGuard.Operation operation) throws Exception {
        Method method = ConsentGuard.class.getMethod(methodName, UUID.class);
        RequiresConsent annotation = method.getAnnotation(RequiresConsent.class);
        assertNotNull(annotation, methodName + " must declare @RequiresConsent");
        assertEquals(operation, annotation.value());
    }

    private void accept(PolicyType type, PolicyDocument doc) {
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
        PolicyDocument draft = PolicyDocument.draft(UUID.randomUUID(), type, version, HASH, creator);
        policies.createDraft(draft);
        PolicyDocument approved = draft.submitForReview(approver);
        policies.byId.put(approved.id(), approved);
        PolicyDocument published = approved.activate(NOW.minusSeconds(120), NOW.minusSeconds(60));
        policies.byId.put(published.id(), published);
        return published;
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
            return true;
        }

        @Override
        public boolean publish(UUID documentId, Instant publishedAt, Instant effectiveAt) {
            return true;
        }
    }
}
