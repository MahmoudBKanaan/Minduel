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
import com.minduel.matchmaking.application.JoinQueueResult;
import com.minduel.matchmaking.application.JoinRandomQueueCommand;
import com.minduel.matchmaking.application.JoinRandomQueueUseCase;
import com.minduel.matchmaking.application.QueueDeniedException;
import com.minduel.matchmaking.application.QueueJoinEligibilityService;
import com.minduel.matchmaking.application.StateConflictException;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integration-style coverage for random queue join (KB §8.2 / §11.1 / BR-001): one active live
 * context, principal-scoped idempotency replay, and complete assessment vector requirement.
 */
final class JoinRandomQueueIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-07-19T16:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Accounts accounts;
    private AdultPolicies adult;
    private MatchingConsent consent;
    private AssessmentVectors vectors;
    private LiveContexts live;
    private Memberships memberships;
    private Sessions sessions;
    private JoinRandomQueueUseCase useCase;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        accounts = new Accounts();
        adult = new AdultPolicies();
        consent = new MatchingConsent();
        vectors = new AssessmentVectors();
        live = new LiveContexts();
        memberships = new Memberships();
        sessions = new Sessions();
        QueueJoinEligibilityService eligibility = InMemoryQueuePorts.eligibility(
                accounts,
                adult,
                consent,
                vectors,
                new Protocols(),
                new Boundaries(),
                live,
                new RateLimits(),
                new Competitions(),
                new Churn());
        useCase = new JoinRandomQueueUseCase(
                eligibility, memberships, live, new Regions(), sessions, CLOCK);
        accountId = UUID.randomUUID();
        accounts.active.add(accountId);
        adult.eligible.add(accountId);
        consent.consented.add(accountId);
        vectors.complete.add(accountId);
        sessions.active.put(accountId, UUID.randomUUID());
    }

    @Test
    void joinsRandomQueueWhenEligible() {
        JoinQueueResult result = useCase.join(command("join-random-integ-001"), actor(accountId));
        assertTrue(result.partition().startsWith("queue:en:RANDOM:RANDOM:"));
        assertTrue(memberships.findByAccount(accountId).isPresent());
        assertEquals(LiveContextPort.Kind.QUEUE, live.find(accountId).orElseThrow().kind());
    }

    @Test
    void oneActiveLiveContextRejectsSecondJoin() {
        useCase.join(command("join-random-integ-001"), actor(accountId));
        // Different idempotency key — still blocked by BR-001 live context.
        assertThrows(
                StateConflictException.class,
                () -> useCase.join(command("join-random-integ-002"), actor(accountId)));
    }

    @Test
    void existingBattleContextBlocksJoin() {
        live.put(
                accountId,
                new LiveContextPort.LiveContext(LiveContextPort.Kind.BATTLE, UUID.randomUUID()));
        assertThrows(
                StateConflictException.class,
                () -> useCase.join(command("join-random-integ-003"), actor(accountId)));
    }

    @Test
    void duplicateIdempotencyReplaysSameMembership() {
        JoinQueueResult first = useCase.join(command("join-random-integ-004"), actor(accountId));
        JoinQueueResult second = useCase.join(command("join-random-integ-004"), actor(accountId));
        assertEquals(first.queueMembershipId(), second.queueMembershipId());
        assertEquals(first.partition(), second.partition());
        assertEquals(first.joinedAt(), second.joinedAt());
    }

    @Test
    void requiresCompleteEligibleVectorForRandomMode() {
        vectors.complete.remove(accountId);
        QueueDeniedException ex = assertThrows(
                QueueDeniedException.class,
                () -> useCase.join(command("join-random-integ-005"), actor(accountId)));
        assertEquals(DenialReason.ASSESSMENT_REQUIRED, ex.eligibility().reason().orElseThrow());
        assertTrue(memberships.findByAccount(accountId).isEmpty());
        assertTrue(live.find(accountId).isEmpty());
    }

    private static JoinRandomQueueCommand command(String idempotencyKey) {
        return new JoinRandomQueueCommand(
                JoinRandomQueueCommand.Language.en,
                "1",
                List.of(),
                true,
                JoinRandomQueueCommand.NetworkClass.HIGH,
                idempotencyKey);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }
}
