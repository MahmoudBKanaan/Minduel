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
import com.minduel.matchmaking.application.JoinCompetitionQueueCommand;
import com.minduel.matchmaking.application.JoinCompetitionQueueUseCase;
import com.minduel.matchmaking.application.JoinQueueResult;
import com.minduel.matchmaking.application.QueueDeniedException;
import com.minduel.matchmaking.application.QueueJoinEligibilityService;
import com.minduel.matchmaking.application.port.CompetitionJoinabilityPort;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integration-style coverage for competition queue join (KB §8.3 / §11.1): exact competition
 * version and language isolation; suspended/inactive content is not joinable.
 */
final class JoinCompetitionQueueIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-07-19T16:30:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Accounts accounts;
    private AdultPolicies adult;
    private MatchingConsent consent;
    private AssessmentVectors vectors;
    private Competitions competitions;
    private LiveContexts live;
    private Memberships memberships;
    private JoinCompetitionQueueUseCase useCase;
    private UUID accountId;
    private UUID competitionVersionId;

    @BeforeEach
    void setUp() {
        accounts = new Accounts();
        adult = new AdultPolicies();
        consent = new MatchingConsent();
        vectors = new AssessmentVectors();
        competitions = new Competitions();
        live = new LiveContexts();
        memberships = new Memberships();
        Sessions sessions = new Sessions();
        QueueJoinEligibilityService eligibility = InMemoryQueuePorts.eligibility(
                accounts,
                adult,
                consent,
                vectors,
                new Protocols(),
                new Boundaries(),
                live,
                new RateLimits(),
                competitions,
                new Churn());
        useCase = new JoinCompetitionQueueUseCase(eligibility, memberships, live, new Regions(), sessions, CLOCK);
        accountId = UUID.randomUUID();
        competitionVersionId = UUID.randomUUID();
        accounts.active.add(accountId);
        adult.eligible.add(accountId);
        consent.consented.add(accountId);
        sessions.active.put(accountId, UUID.randomUUID());
        competitions.defaultOutcome = CompetitionJoinabilityPort.Outcome.JOINABLE;
    }

    @Test
    void joinsExactCompetitionVersionAndLanguagePartition() {
        // Assessment vector not required for competition join.
        vectors.complete.clear();
        JoinQueueResult result = useCase.join(command(competitionVersionId, "join-comp-integ-001"), actor(accountId));
        assertTrue(result.partition().contains(competitionVersionId.toString()));
        assertTrue(result.partition().startsWith("queue:en:COMPETITION:"));
        assertEquals(
                competitionVersionId,
                memberships.findByAccount(accountId).orElseThrow().partition().competitionVersionId());
        assertEquals(
                "en",
                memberships.findByAccount(accountId).orElseThrow().partition().language());
    }

    @Test
    void languageMismatchAgainstCompetitionContentIsDenied() {
        competitions.byId.put(competitionVersionId, CompetitionJoinabilityPort.Outcome.LANGUAGE_MISMATCH);
        QueueDeniedException ex = assertThrows(
                QueueDeniedException.class,
                () -> useCase.join(command(competitionVersionId, "join-comp-integ-002"), actor(accountId)));
        assertEquals(DenialReason.LANGUAGE_MISMATCH, ex.eligibility().reason().orElseThrow());
        assertTrue(memberships.findByAccount(accountId).isEmpty());
    }

    @Test
    void suspendedOrInactiveCompetitionIsNotJoinable() {
        // Suspended / retired / draft content surfaces as NOT_JOINABLE (never peer-specific).
        competitions.byId.put(competitionVersionId, CompetitionJoinabilityPort.Outcome.NOT_JOINABLE);
        QueueDeniedException ex = assertThrows(
                QueueDeniedException.class,
                () -> useCase.join(command(competitionVersionId, "join-comp-integ-003"), actor(accountId)));
        assertEquals(
                DenialReason.COMPETITION_NOT_JOINABLE, ex.eligibility().reason().orElseThrow());
        assertTrue(ex.getMessage().toLowerCase().contains("competition")
                || ex.publicReasonCode().equals("COMPETITION_NOT_JOINABLE"));
        assertTrue(memberships.findByAccount(accountId).isEmpty());
        assertTrue(live.find(accountId).isEmpty());
    }

    @Test
    void differentCompetitionVersionProducesDifferentPartition() {
        UUID otherVersion = UUID.randomUUID();
        competitions.byId.put(competitionVersionId, CompetitionJoinabilityPort.Outcome.JOINABLE);
        competitions.byId.put(otherVersion, CompetitionJoinabilityPort.Outcome.JOINABLE);

        JoinQueueResult first = useCase.join(command(competitionVersionId, "join-comp-integ-004"), actor(accountId));
        // Clear live context to allow second join as a separate account scenario.
        UUID secondAccount = UUID.randomUUID();
        accounts.active.add(secondAccount);
        adult.eligible.add(secondAccount);
        consent.consented.add(secondAccount);

        JoinQueueResult second = useCase.join(command(otherVersion, "join-comp-integ-005"), actor(secondAccount));
        assertTrue(first.partition().contains(competitionVersionId.toString()));
        assertTrue(second.partition().contains(otherVersion.toString()));
        assertTrue(!first.partition().equals(second.partition()));
    }

    private JoinCompetitionQueueCommand command(UUID versionId, String idempotencyKey) {
        return new JoinCompetitionQueueCommand(
                versionId,
                JoinCompetitionQueueCommand.Language.en,
                "1",
                true,
                JoinCompetitionQueueCommand.NetworkClass.HIGH,
                idempotencyKey);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }
}
