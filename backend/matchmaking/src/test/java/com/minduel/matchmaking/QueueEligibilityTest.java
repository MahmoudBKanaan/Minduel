package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.InMemoryQueuePorts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Accounts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.AdultPolicies;
import com.minduel.matchmaking.application.InMemoryQueuePorts.AssessmentVectors;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Boundaries;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Churn;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Competitions;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.MatchingConsent;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Protocols;
import com.minduel.matchmaking.application.InMemoryQueuePorts.RateLimits;
import com.minduel.matchmaking.application.QueueJoinEligibilityService;
import com.minduel.matchmaking.application.port.CompetitionJoinabilityPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Hard-filter eligibility (KB §11.1). Every public denial is covered; filters never use protected
 * attributes (nationality, ethnicity, exact location, etc.).
 */
final class QueueEligibilityTest {
    private static final Instant NOW = Instant.parse("2026-07-19T15:00:00Z");

    private Accounts accounts;
    private AdultPolicies adult;
    private MatchingConsent consent;
    private AssessmentVectors vectors;
    private Boundaries boundaries;
    private LiveContexts live;
    private RateLimits rate;
    private Churn churn;
    private Competitions competitions;
    private QueueJoinEligibilityService eligibility;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        accounts = new Accounts();
        adult = new AdultPolicies();
        consent = new MatchingConsent();
        vectors = new AssessmentVectors();
        boundaries = new Boundaries();
        live = new LiveContexts();
        rate = new RateLimits();
        churn = new Churn();
        competitions = new Competitions();
        eligibility = InMemoryQueuePorts.eligibility(
                accounts, adult, consent, vectors, new Protocols(), boundaries, live, rate, competitions, churn);
        accountId = UUID.randomUUID();
        fullyEligible(accountId);
    }

    @Test
    void allowedWhenAllHardFiltersPass() {
        QueueEligibility outcome = eligibility.evaluateRandom(checks(accountId));
        assertTrue(outcome.allowed());
        assertEquals("ALLOWED", outcome.publicReasonCode());
    }

    @Test
    void hardFilter_readinessRequiredWhenMicrophoneNotReady() {
        assertDenied(
                eligibility.evaluateRandom(
                        new QueueJoinEligibilityService.CommonChecks(accountId, "en", "1", List.of(), false, NOW)),
                DenialReason.READINESS_REQUIRED);
    }

    @Test
    void hardFilter_accountNotEligible() {
        accounts.active.remove(accountId);
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.ACCOUNT_NOT_ELIGIBLE);
    }

    @Test
    void hardFilter_adultOrPolicyRequired() {
        adult.eligible.remove(accountId);
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.ADULT_OR_POLICY_REQUIRED);
    }

    @Test
    void hardFilter_matchingConsentMapsToAdultOrPolicyRequired() {
        consent.consented.remove(accountId);
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.ADULT_OR_POLICY_REQUIRED);
    }

    @Test
    void hardFilter_protocolIncompatible() {
        assertDenied(
                eligibility.evaluateRandom(new QueueJoinEligibilityService.CommonChecks(
                        accountId, "en", "legacy-0", List.of(), true, NOW)),
                DenialReason.PROTOCOL_INCOMPATIBLE);
    }

    @Test
    void hardFilter_languageMismatch() {
        assertDenied(
                eligibility.evaluateRandom(
                        new QueueJoinEligibilityService.CommonChecks(accountId, "fr", "1", List.of(), true, NOW)),
                DenialReason.LANGUAGE_MISMATCH);
    }

    @Test
    void hardFilter_contentBoundariesPairingUnavailable() {
        boundaries.acceptAll = false;
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.PAIRING_UNAVAILABLE);
    }

    @Test
    void hardFilter_liveContextConflict() {
        live.put(accountId, new LiveContextPort.LiveContext(LiveContextPort.Kind.BATTLE, UUID.randomUUID()));
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.LIVE_CONTEXT_CONFLICT);
    }

    @Test
    void hardFilter_temporarilyRestrictedByChurnCooldown() {
        churn.applyCancelCooldown(accountId, NOW.minusSeconds(1));
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.TEMPORARILY_RESTRICTED);
    }

    @Test
    void hardFilter_assessmentRequiredForRandomOnly() {
        vectors.complete.remove(accountId);
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.ASSESSMENT_REQUIRED);
        // Competition does not require assessment vector.
        competitions.defaultOutcome = CompetitionJoinabilityPort.Outcome.JOINABLE;
        assertTrue(eligibility
                .evaluateCompetition(checks(accountId), UUID.randomUUID())
                .allowed());
    }

    @Test
    void hardFilter_blocksCommercialRandomWhenAssessmentNotProductionApproved() {
        // Ticket 2394: even with a complete personal vector, candidate catalogue cannot unlock commercial queues.
        vectors.productionApprovedAssessmentAndVector = false;
        assertDenied(eligibility.evaluateRandom(checks(accountId)), DenialReason.ASSESSMENT_NOT_PRODUCTION_APPROVED);
        assertTrue(eligibility
                .evaluateCompetition(checks(accountId), UUID.randomUUID())
                .allowed());
    }

    @Test
    void hardFilter_competitionNotJoinable() {
        competitions.defaultOutcome = CompetitionJoinabilityPort.Outcome.NOT_JOINABLE;
        assertDenied(
                eligibility.evaluateCompetition(checks(accountId), UUID.randomUUID()),
                DenialReason.COMPETITION_NOT_JOINABLE);
    }

    @Test
    void hardFilter_competitionLanguageMismatch() {
        competitions.defaultOutcome = CompetitionJoinabilityPort.Outcome.LANGUAGE_MISMATCH;
        assertDenied(
                eligibility.evaluateCompetition(checks(accountId), UUID.randomUUID()), DenialReason.LANGUAGE_MISMATCH);
    }

    @Test
    void hardFilter_rateLimitTemporarilyRestricted() {
        rate.admit = false;
        assertFalse(eligibility.tryConsumeRateLimit(accountId));
    }

    @Test
    void everyDenialReasonHasSafePublicTextWithoutProtectedAttributes() {
        String[] protectedHints = {
            "nationality",
            "ethnicity",
            "race",
            "religion",
            "exact location",
            "gps",
            "latitude",
            "protected",
            "threshold",
            "user id",
            "blocked by"
        };
        for (DenialReason reason : DenialReason.values()) {
            QueueEligibility denied = QueueEligibility.denied(reason);
            String message = denied.publicMessage().toLowerCase(Locale.ROOT);
            QueueEligibility.assertSafePublicText(denied.publicMessage());
            for (String hint : protectedHints) {
                assertFalse(message.contains(hint), () -> reason + " message must not mention " + hint);
            }
        }
    }

    @Test
    void eligibilityDoesNotAcceptProtectedAttributeInputs() {
        // Hard filters only consume account, language, protocol, boundaries, readiness, competition id —
        // never nationality/ethnicity/exact location parameters on the public API surface.
        assertEquals(6, QueueJoinEligibilityService.CommonChecks.class.getRecordComponents().length);
        var names = java.util.Arrays.stream(QueueJoinEligibilityService.CommonChecks.class.getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName)
                .toList();
        assertTrue(names.contains("accountId"));
        assertTrue(names.contains("language"));
        assertTrue(names.contains("protocolVersion"));
        assertFalse(names.stream().anyMatch(n -> n.toLowerCase(Locale.ROOT).contains("nation")));
        assertFalse(names.stream().anyMatch(n -> n.toLowerCase(Locale.ROOT).contains("ethnic")));
        assertFalse(names.stream().anyMatch(n -> n.toLowerCase(Locale.ROOT).contains("location")));
    }

    private void fullyEligible(UUID id) {
        accounts.active.add(id);
        adult.eligible.add(id);
        consent.consented.add(id);
        vectors.complete.add(id);
    }

    private QueueJoinEligibilityService.CommonChecks checks(UUID id) {
        return new QueueJoinEligibilityService.CommonChecks(id, "en", "1", List.of(), true, NOW);
    }

    private static void assertDenied(QueueEligibility outcome, DenialReason expected) {
        assertTrue(outcome.denied());
        assertEquals(expected, outcome.reason().orElseThrow());
        QueueEligibility.assertSafePublicText(outcome.publicMessage());
    }
}
