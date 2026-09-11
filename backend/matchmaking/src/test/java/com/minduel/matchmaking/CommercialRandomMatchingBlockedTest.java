package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.InMemoryQueuePorts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Accounts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.AdultPolicies;
import com.minduel.matchmaking.application.InMemoryQueuePorts.AssessmentVectors;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Boundaries;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Churn;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Competitions;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.MatchingConsent;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Memberships;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Protocols;
import com.minduel.matchmaking.application.InMemoryQueuePorts.RateLimits;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Regions;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Sessions;
import com.minduel.matchmaking.application.JoinRandomQueueCommand;
import com.minduel.matchmaking.application.JoinRandomQueueUseCase;
import com.minduel.matchmaking.application.QueueDeniedException;
import com.minduel.matchmaking.application.QueueJoinEligibilityService;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import com.minduel.matchmaking.infrastructure.config.ConfigBackedAssessmentCatalogueGate;
import com.minduel.matchmaking.infrastructure.config.FailClosedAssessmentVectorAdapter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2394 [TEST]: Block commercial random matching when no production-approved
 * assessment/vector version exists.
 */
final class CommercialRandomMatchingBlockedTest {
    private static final Instant NOW = Instant.parse("2026-07-26T20:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Accounts accounts;
    private AdultPolicies adult;
    private MatchingConsent consent;
    private AssessmentVectors vectors;
    private QueueJoinEligibilityService eligibility;
    private JoinRandomQueueUseCase join;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        accounts = new Accounts();
        adult = new AdultPolicies();
        consent = new MatchingConsent();
        vectors = new AssessmentVectors();
        LiveContexts live = new LiveContexts();
        RateLimits rate = new RateLimits();
        Memberships memberships = new Memberships();
        eligibility = InMemoryQueuePorts.eligibility(
                accounts,
                adult,
                consent,
                vectors,
                new Protocols(),
                new Boundaries(),
                live,
                rate,
                new Competitions(),
                new Churn());
        join = new JoinRandomQueueUseCase(eligibility, memberships, live, new Regions(), new Sessions(), CLOCK);
        accountId = UUID.randomUUID();
        accounts.active.add(accountId);
        adult.eligible.add(accountId);
        consent.consented.add(accountId);
        vectors.complete.add(accountId);
    }

    @Test
    void evaluateRandomDeniedWhenCatalogueNotProductionApproved() {
        vectors.productionApprovedAssessmentAndVector = false;
        QueueEligibility outcome = eligibility.evaluateRandom(checks(accountId));
        assertTrue(outcome.denied());
        assertEquals(
                DenialReason.ASSESSMENT_NOT_PRODUCTION_APPROVED,
                outcome.reason().orElseThrow());
    }

    @Test
    void joinRandomQueueThrowsWhenNoProductionApprovedAssessmentVersion() {
        vectors.productionApprovedAssessmentAndVector = false;
        ActorContext actor = new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
        QueueDeniedException ex = assertThrows(QueueDeniedException.class, () -> join.join(validCommand(), actor));
        assertEquals(
                DenialReason.ASSESSMENT_NOT_PRODUCTION_APPROVED,
                ex.eligibility().reason().orElseThrow());
    }

    @Test
    void competitionJoinNotBlockedByCommercialAssessmentGate() {
        vectors.productionApprovedAssessmentAndVector = false;
        vectors.complete.clear();
        // competition path must still evaluate without requiring production ACP for random
        assertTrue(eligibility
                .evaluateCompetition(checks(accountId), UUID.randomUUID())
                .allowed());
    }

    @Test
    void failClosedConfigAdapterDefaultsToBlockingCommercialMatching() {
        ConfigBackedAssessmentCatalogueGate gate = new ConfigBackedAssessmentCatalogueGate(false);
        FailClosedAssessmentVectorAdapter adapter = new FailClosedAssessmentVectorAdapter(gate, id -> true);
        assertTrue(adapter.hasCompleteEligibleVector(accountId));
        assertTrue(!adapter.hasProductionApprovedAssessmentAndVectorVersion());
        QueueEligibility outcome = CommercialRandomMatchingPolicyViaAdapter(adapter, accountId);
        assertEquals(
                DenialReason.ASSESSMENT_NOT_PRODUCTION_APPROVED,
                outcome.reason().orElseThrow());
    }

    @Test
    void configTrueAllowsCatalogueGateWhenPersonalVectorPresent() {
        ConfigBackedAssessmentCatalogueGate gate = new ConfigBackedAssessmentCatalogueGate(true);
        FailClosedAssessmentVectorAdapter adapter = new FailClosedAssessmentVectorAdapter(gate, id -> true);
        assertTrue(adapter.hasProductionApprovedAssessmentAndVectorVersion());
        QueueEligibility outcome = CommercialRandomMatchingPolicyViaAdapter(adapter, accountId);
        assertTrue(outcome.allowed());
    }

    private static QueueEligibility CommercialRandomMatchingPolicyViaAdapter(
            FailClosedAssessmentVectorAdapter adapter, UUID accountId) {
        return com.minduel.matchmaking.domain.CommercialRandomMatchingPolicy.evaluateRandomMatching(
                adapter.hasProductionApprovedAssessmentAndVectorVersion(),
                adapter.hasCompleteEligibleVector(accountId));
    }

    private static QueueJoinEligibilityService.CommonChecks checks(UUID id) {
        return new QueueJoinEligibilityService.CommonChecks(id, "en", "1", List.of(), true, NOW);
    }

    private static JoinRandomQueueCommand validCommand() {
        return new JoinRandomQueueCommand(
                JoinRandomQueueCommand.Language.en,
                "1",
                List.of(),
                true,
                JoinRandomQueueCommand.NetworkClass.HIGH,
                "idem-2394-" + UUID.randomUUID());
    }
}
