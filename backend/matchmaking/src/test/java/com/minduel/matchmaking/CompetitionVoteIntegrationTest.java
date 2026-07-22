package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.CompetitionVoteService;
import com.minduel.matchmaking.application.CompetitionVoteService.CastVoteCommand;
import com.minduel.matchmaking.application.CompetitionVoteService.NegotiationState;
import com.minduel.matchmaking.application.CompetitionVoteService.NegotiationView;
import com.minduel.matchmaking.application.CompetitionVoteService.OpenNegotiationCommand;
import com.minduel.matchmaking.application.CompetitionVoteService.VoteValue;
import com.minduel.matchmaking.application.ObjectForbiddenException;
import com.minduel.matchmaking.application.StateConflictException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Competition negotiation integration (KB FR-018 / §8.2): common choice, conflicts, second set,
 * neutral fallback, timeout, and leave without revealing private votes.
 */
final class CompetitionVoteIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-21T10:00:00Z");

    private AtomicReference<Instant> now;
    private CompetitionVoteService service;
    private UUID matchId;
    private UUID accountA;
    private UUID accountB;
    private List<UUID> options;
    private UUID neutral;

    @BeforeEach
    void setUp() {
        now = new AtomicReference<>(T0);
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        service = new CompetitionVoteService(clock, Duration.ofSeconds(45));
        matchId = UUID.randomUUID();
        accountA = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        accountB = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
        options = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        neutral = UUID.randomUUID();
        open();
    }

    @Test
    void commonChoiceAgreesOnSharedOption() {
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_3), actor(accountA));
        NegotiationView agreed =
                service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_3), actor(accountB));
        assertEquals(NegotiationState.AGREED, agreed.state());
        assertEquals(options.get(2), agreed.agreedCompetitionVersionId());
        // After agreement, both still only see public agreed id — not a private ballot dump.
        assertNull(opponentPrivateVoteField(agreed));
    }

    @Test
    void conflictingVotesStayOpenWithoutLeak() {
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountA));
        NegotiationView conflict =
                service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_2), actor(accountB));
        assertEquals(NegotiationState.AWAITING_VOTES, conflict.state());
        assertNull(conflict.agreedCompetitionVersionId());
        assertTrue(conflict.selfHasVoted());
        assertTrue(conflict.opponentHasVoted());
        assertNull(opponentPrivateVoteField(conflict));
    }

    @Test
    void secondSetAfterTimeoutThenAgreement() {
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountA));
        // B leaves without voting → timeout.
        now.set(T0.plusSeconds(50));
        NegotiationView timedOut = service.getView(matchId, actor(accountA));
        assertEquals(NegotiationState.TIMED_OUT_NO_AGREEMENT, timedOut.state());

        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        NegotiationView second = service.offerSecondSet(matchId, List.of(s1, s2), actor(accountB));
        assertEquals(NegotiationState.SECOND_SET_OFFERED, second.state());
        assertEquals(1, second.optionSetIndex());
        assertEquals(List.of(s1, s2), second.visibleOptions());
        // Fresh ballot: prior votes cleared for second set.
        assertFalse(second.selfHasVoted());
        assertFalse(second.opponentHasVoted());

        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountA));
        NegotiationView agreed =
                service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountB));
        assertEquals(NegotiationState.AGREED, agreed.state());
        assertEquals(s1, agreed.agreedCompetitionVersionId());
    }

    @Test
    void bothNeutralTriggersApprovedFallback() {
        service.castVote(new CastVoteCommand(matchId, VoteValue.NEUTRAL), actor(accountA));
        NegotiationView fallback =
                service.castVote(new CastVoteCommand(matchId, VoteValue.NEUTRAL), actor(accountB));
        assertEquals(NegotiationState.NEUTRAL_FALLBACK, fallback.state());
        assertEquals(neutral, fallback.agreedCompetitionVersionId());
    }

    @Test
    void timeoutOnSecondSetAppliesNeutralFallback() {
        now.set(T0.plusSeconds(50));
        service.getView(matchId, actor(accountA));
        UUID s1 = UUID.randomUUID();
        service.offerSecondSet(matchId, List.of(s1), actor(accountA));
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountA));
        // B never votes on second set.
        now.set(T0.plusSeconds(100));
        NegotiationView end = service.getView(matchId, actor(accountA));
        assertEquals(NegotiationState.NEUTRAL_FALLBACK, end.state());
        assertEquals(neutral, end.agreedCompetitionVersionId());
    }

    @Test
    void leaveWithoutVotingDoesNotRevealPrivateBallot() {
        // A votes privately; B "leaves" (never votes, not a participant action on leave API).
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_4), actor(accountA));
        NegotiationView bView = service.getView(matchId, actor(accountB));
        assertTrue(bView.opponentHasVoted());
        assertFalse(bView.selfHasVoted());
        assertNull(bView.agreedCompetitionVersionId());
        assertNull(opponentPrivateVoteField(bView));

        // Leaver cannot be a third party.
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.getView(matchId, actor(UUID.randomUUID())));

        now.set(T0.plusSeconds(50));
        NegotiationView afterLeaveTimeout = service.getView(matchId, actor(accountB));
        assertEquals(NegotiationState.TIMED_OUT_NO_AGREEMENT, afterLeaveTimeout.state());
        assertNull(afterLeaveTimeout.agreedCompetitionVersionId());
        // Still no opponent option leaked.
        assertNull(opponentPrivateVoteField(afterLeaveTimeout));
    }

    @Test
    void secondSetOnlyOnce() {
        now.set(T0.plusSeconds(50));
        service.getView(matchId, actor(accountA));
        service.offerSecondSet(matchId, List.of(UUID.randomUUID()), actor(accountA));
        assertThrows(
                StateConflictException.class,
                () -> service.offerSecondSet(matchId, List.of(UUID.randomUUID()), actor(accountA)));
    }

    private void open() {
        service.open(
                new OpenNegotiationCommand(matchId, accountA, accountB, options, neutral),
                actor(accountA));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    /** NegotiationView must not expose opponent private vote content. */
    private static Object opponentPrivateVoteField(NegotiationView view) {
        return java.util.Arrays.stream(NegotiationView.class.getRecordComponents())
                .filter(c -> {
                    String n = c.getName().toLowerCase();
                    return n.contains("opponentvote")
                            || n.contains("opponentchoice")
                            || n.equals("privatevotes");
                })
                .findFirst()
                .map(c -> {
                    try {
                        return c.getAccessor().invoke(view);
                    } catch (ReflectiveOperationException ex) {
                        throw new AssertionError(ex);
                    }
                })
                .orElse(null);
    }
}
