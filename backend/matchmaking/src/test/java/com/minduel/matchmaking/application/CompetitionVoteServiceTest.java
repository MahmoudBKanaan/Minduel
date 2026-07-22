package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.CompetitionVoteService.CastVoteCommand;
import com.minduel.matchmaking.application.CompetitionVoteService.NegotiationState;
import com.minduel.matchmaking.application.CompetitionVoteService.NegotiationView;
import com.minduel.matchmaking.application.CompetitionVoteService.OpenNegotiationCommand;
import com.minduel.matchmaking.application.CompetitionVoteService.VoteValue;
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

final class CompetitionVoteServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-20T12:00:00Z");

    private AtomicReference<Instant> now;
    private CompetitionVoteService service;
    private UUID matchId;
    private UUID accountA;
    private UUID accountB;
    private UUID opt1;
    private UUID opt2;
    private UUID opt3;
    private UUID opt4;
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
        service = new CompetitionVoteService(clock, Duration.ofSeconds(60));
        matchId = UUID.randomUUID();
        accountA = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        accountB = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
        opt1 = UUID.randomUUID();
        opt2 = UUID.randomUUID();
        opt3 = UUID.randomUUID();
        opt4 = UUID.randomUUID();
        neutral = UUID.randomUUID();
    }

    @Test
    void storesPrivateVoteAndAgreesOnCommonOption() {
        open();
        NegotiationView afterA = service.castVote(
                new CastVoteCommand(matchId, VoteValue.OPTION_2), actor(accountA));
        assertEquals(NegotiationState.AWAITING_VOTES, afterA.state());
        assertTrue(afterA.selfHasVoted());
        assertFalse(afterA.opponentHasVoted());
        assertNull(afterA.agreedCompetitionVersionId());

        // Opponent view: sees that A voted but not which option.
        NegotiationView viewB = service.getView(matchId, actor(accountB));
        assertTrue(viewB.opponentHasVoted());
        assertFalse(viewB.selfHasVoted());
        assertNull(viewB.agreedCompetitionVersionId());
        assertFalse(service.wouldLeakOpponentVote(matchId, accountB));

        NegotiationView agreed = service.castVote(
                new CastVoteCommand(matchId, VoteValue.OPTION_2), actor(accountB));
        assertEquals(NegotiationState.AGREED, agreed.state());
        assertEquals(opt2, agreed.agreedCompetitionVersionId());
    }

    @Test
    void neverRevealsOpponentPrivateVotePrematurely() {
        open();
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountA));
        NegotiationView forB = service.getView(matchId, actor(accountB));
        // Public view has no opponentVote field; only boolean flag.
        assertTrue(forB.opponentHasVoted());
        assertNull(forB.agreedCompetitionVersionId());
        // Reflection guard: NegotiationView must not expose opponent vote value.
        assertTrue(
                java.util.Arrays.stream(NegotiationView.class.getRecordComponents())
                        .noneMatch(c -> c.getName().toLowerCase().contains("opponentvote")
                                || c.getName().equals("opponentChoice")));
    }

    @Test
    void bothNeutralSelectsNeutralFallback() {
        open();
        service.castVote(new CastVoteCommand(matchId, VoteValue.NEUTRAL), actor(accountA));
        NegotiationView result = service.castVote(
                new CastVoteCommand(matchId, VoteValue.NEUTRAL), actor(accountB));
        assertEquals(NegotiationState.NEUTRAL_FALLBACK, result.state());
        assertEquals(neutral, result.agreedCompetitionVersionId());
    }

    @Test
    void timeoutOffersSecondSetThenNeutralFallback() {
        open();
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountA));
        // B does not vote.
        now.set(T0.plusSeconds(61));
        NegotiationView timedOut = service.getView(matchId, actor(accountA));
        assertEquals(NegotiationState.TIMED_OUT_NO_AGREEMENT, timedOut.state());
        assertNull(timedOut.agreedCompetitionVersionId());

        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        NegotiationView second = service.offerSecondSet(matchId, List.of(s1, s2), actor(accountA));
        assertEquals(NegotiationState.SECOND_SET_OFFERED, second.state());
        assertEquals(1, second.optionSetIndex());
        assertEquals(List.of(s1, s2), second.visibleOptions());

        // Disagreement again → timeout → neutral.
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_1), actor(accountA));
        service.castVote(new CastVoteCommand(matchId, VoteValue.OPTION_2), actor(accountB));
        now.set(T0.plusSeconds(130));
        NegotiationView fallback = service.getView(matchId, actor(accountA));
        assertEquals(NegotiationState.NEUTRAL_FALLBACK, fallback.state());
        assertEquals(neutral, fallback.agreedCompetitionVersionId());
    }

    @Test
    void nonParticipantCannotVoteOrView() {
        open();
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.castVote(
                        new CastVoteCommand(matchId, VoteValue.OPTION_1),
                        actor(UUID.randomUUID())));
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.getView(matchId, actor(UUID.randomUUID())));
    }

    @Test
    void secondSetOnlyOnceAfterTimeout() {
        open();
        now.set(T0.plusSeconds(61));
        service.getView(matchId, actor(accountA));
        service.offerSecondSet(matchId, List.of(UUID.randomUUID()), actor(accountA));
        assertThrows(
                StateConflictException.class,
                () -> service.offerSecondSet(matchId, List.of(UUID.randomUUID()), actor(accountA)));
    }

    private void open() {
        service.open(
                new OpenNegotiationCommand(
                        matchId,
                        accountA,
                        accountB,
                        List.of(opt1, opt2, opt3, opt4),
                        neutral),
                actor(accountA));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }
}
