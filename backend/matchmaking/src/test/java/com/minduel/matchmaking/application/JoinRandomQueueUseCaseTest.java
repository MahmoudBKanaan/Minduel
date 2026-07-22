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
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class JoinRandomQueueUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-19T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Accounts accounts;
    private AdultPolicies adult;
    private MatchingConsent consent;
    private AssessmentVectors vectors;
    private Boundaries boundaries;
    private LiveContexts live;
    private RateLimits rate;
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
        boundaries = new Boundaries();
        live = new LiveContexts();
        rate = new RateLimits();
        memberships = new Memberships();
        sessions = new Sessions();
        Churn churn = new Churn();
        QueueJoinEligibilityService eligibility = InMemoryQueuePorts.eligibility(
                accounts,
                adult,
                consent,
                vectors,
                new Protocols(),
                boundaries,
                live,
                rate,
                new Competitions(),
                churn);
        useCase = new JoinRandomQueueUseCase(
                eligibility, memberships, live, new Regions(), sessions, CLOCK);
        accountId = UUID.randomUUID();
        eligible(accountId);
    }

    @Test
    void requiresAuthenticatedOwner() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.join(validCommand(), unauthenticated()));
    }

    @Test
    void joinsWhenAllHardFiltersPass() {
        JoinQueueResult result = useCase.join(validCommand(), actor(accountId));
        assertTrue(result.partition().startsWith("queue:en:RANDOM:RANDOM:v1:"));
        assertEquals(NOW, result.joinedAt().toInstant());
        assertTrue(memberships.findByAccount(accountId).isPresent());
        assertTrue(live.find(accountId).isPresent());
        assertEquals(LiveContextPort.Kind.QUEUE, live.find(accountId).orElseThrow().kind());
    }

    @Test
    void deniesInactiveAccount() {
        accounts.active.remove(accountId);
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.ACCOUNT_NOT_ELIGIBLE, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesMissingAdultPolicies() {
        adult.eligible.remove(accountId);
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.ADULT_OR_POLICY_REQUIRED, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesMissingMatchingConsent() {
        consent.consented.remove(accountId);
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.ADULT_OR_POLICY_REQUIRED, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesIncompleteAssessmentVector() {
        vectors.complete.remove(accountId);
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.ASSESSMENT_REQUIRED, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesIncompatibleProtocol() {
        JoinRandomQueueCommand badProtocol = new JoinRandomQueueCommand(
                JoinRandomQueueCommand.Language.en,
                "legacy-0",
                List.of(),
                true,
                JoinRandomQueueCommand.NetworkClass.HIGH,
                "join-random-queue-01");
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(badProtocol, actor(accountId)));
        assertEquals(DenialReason.PROTOCOL_INCOMPATIBLE, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesIncompatibleContentBoundaries() {
        boundaries.acceptAll = false;
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.PAIRING_UNAVAILABLE, ex.eligibility().reason().orElseThrow());
    }

    @Test
    void deniesExistingLiveContext() {
        live.put(accountId, new LiveContextPort.LiveContext(LiveContextPort.Kind.BATTLE, UUID.randomUUID()));
        assertThrows(StateConflictException.class, () -> useCase.join(validCommand(), actor(accountId)));
    }

    @Test
    void deniesWhenRateLimitedWithoutThresholdLeak() {
        rate.admit = false;
        QueueDeniedException ex =
                assertThrows(QueueDeniedException.class, () -> useCase.join(validCommand(), actor(accountId)));
        assertEquals(DenialReason.TEMPORARILY_RESTRICTED, ex.eligibility().reason().orElseThrow());
        QueueEligibility.assertSafePublicText(ex.getMessage());
    }

    @Test
    void replaysIdempotentJoin() {
        JoinQueueResult first = useCase.join(validCommand(), actor(accountId));
        JoinQueueResult second = useCase.join(validCommand(), actor(accountId));
        assertEquals(first.queueMembershipId(), second.queueMembershipId());
        assertEquals(first.partition(), second.partition());
    }

    @Test
    void commandRequiresMicrophoneReady() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new JoinRandomQueueCommand(
                        JoinRandomQueueCommand.Language.en,
                        "1",
                        List.of(),
                        false,
                        JoinRandomQueueCommand.NetworkClass.HIGH,
                        "join-random-queue-01"));
    }

    private void eligible(UUID id) {
        accounts.active.add(id);
        adult.eligible.add(id);
        consent.consented.add(id);
        vectors.complete.add(id);
        sessions.active.put(id, UUID.randomUUID());
    }

    private static JoinRandomQueueCommand validCommand() {
        return new JoinRandomQueueCommand(
                JoinRandomQueueCommand.Language.en,
                "1",
                List.of(),
                true,
                JoinRandomQueueCommand.NetworkClass.HIGH,
                "join-random-queue-01");
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static ActorContext unauthenticated() {
        return new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1");
    }
}
