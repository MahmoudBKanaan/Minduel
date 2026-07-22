package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import com.minduel.matchmaking.application.port.CompetitionJoinabilityPort;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class JoinCompetitionQueueUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-19T12:00:00Z");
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
        useCase = new JoinCompetitionQueueUseCase(
                eligibility, memberships, live, new Regions(), sessions, CLOCK);
        accountId = UUID.randomUUID();
        competitionVersionId = UUID.randomUUID();
        accounts.active.add(accountId);
        adult.eligible.add(accountId);
        consent.consented.add(accountId);
        sessions.active.put(accountId, UUID.randomUUID());
        competitions.defaultOutcome = CompetitionJoinabilityPort.Outcome.JOINABLE;
    }

    @Test
    void requiresAuthenticatedOwner() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.join(validCommand(), unauthenticated()));
    }

    @Test
    void requiresMicrophoneReadiness() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new JoinCompetitionQueueCommand(
                        UUID.randomUUID(),
                        JoinCompetitionQueueCommand.Language.en,
                        "1",
                        false,
                        JoinCompetitionQueueCommand.NetworkClass.HIGH,
                        "join-competition-01"));
    }

    @Test
    void joinsExactCompetitionPartitionWithoutRequiringAssessment() {
        // Assessment incomplete — competition join must still succeed.
        vectors.complete.clear();
        JoinQueueResult result = useCase.join(validCommand(), actor(accountId));
        assertTrue(result.partition().contains(competitionVersionId.toString()));
        assertTrue(result.partition().startsWith("queue:en:COMPETITION:"));
        assertTrue(memberships.findByAccount(accountId).isPresent());
    }

    @Test
    void deniesWhenCompetitionNotJoinable() {
        competitions.defaultOutcome = CompetitionJoinabilityPort.Outcome.NOT_JOINABLE;
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.COMPETITION_NOT_JOINABLE, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesWhenCompetitionLanguageMismatches() {
        competitions.defaultOutcome = CompetitionJoinabilityPort.Outcome.LANGUAGE_MISMATCH;
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.LANGUAGE_MISMATCH, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesWhenAccountInactive() {
        accounts.active.remove(accountId);
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.ACCOUNT_NOT_ELIGIBLE, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void replaysIdempotentJoin() {
        JoinQueueResult first = useCase.join(validCommand(), actor(accountId));
        JoinQueueResult second = useCase.join(validCommand(), actor(accountId));
        assertEquals(first.queueMembershipId(), second.queueMembershipId());
    }

    private JoinCompetitionQueueCommand validCommand() {
        return new JoinCompetitionQueueCommand(
                competitionVersionId,
                JoinCompetitionQueueCommand.Language.en,
                "1",
                true,
                JoinCompetitionQueueCommand.NetworkClass.HIGH,
                "join-competition-01");
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static ActorContext unauthenticated() {
        return new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1");
    }
}
