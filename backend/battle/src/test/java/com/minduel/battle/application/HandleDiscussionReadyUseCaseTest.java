package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.HandleDiscussionReadyUseCase.DiscussionReadyCommand;
import com.minduel.battle.application.HandleDiscussionReadyUseCase.DiscussionReadyResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class HandleDiscussionReadyUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private InMemoryRounds rounds;
    private HandleDiscussionReadyUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        useCase = new HandleDiscussionReadyUseCase(aggregates, rounds, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
    }

    @Test
    void readyMovesToReadinessAndTracksActor() {
        BattleAggregate agg = inDiscussion();
        aggregates.put(agg);
        seedRound(1, "DISCUSSION");
        long seq = agg.sequence();

        DiscussionReadyResult result = useCase.handle(
                new DiscussionReadyCommand(battleId, 1, true, false, UUID.randomUUID(), seq),
                actor(accountA));

        assertTrue(result.actorReady());
        assertFalse(result.mutualExtensionApplied());
        assertEquals(RoundState.READINESS, result.roundState());
        assertEquals(1, result.readinessCount());
        assertEquals(Duration.ofSeconds(180), result.maxDiscussionDuration());
    }

    @Test
    void mutualExtensionCapsAtOneHundredEightySeconds() {
        BattleAggregate agg = inDiscussion();
        aggregates.put(agg);
        Instant soft = agg.currentRoundRuntime().orElseThrow().discussionDeadline();
        assertEquals(NOW.plusSeconds(60), soft);

        long seq = agg.sequence();
        DiscussionReadyResult first = useCase.handle(
                new DiscussionReadyCommand(battleId, 1, false, true, UUID.randomUUID(), seq),
                actor(accountA));
        assertFalse(first.mutualExtensionApplied());
        assertEquals(NOW.plusSeconds(60), first.discussionDeadline());

        DiscussionReadyResult second = useCase.handle(
                new DiscussionReadyCommand(
                        battleId, 1, false, true, UUID.randomUUID(), agg.sequence()),
                actor(accountB));
        assertTrue(second.mutualExtensionApplied());
        assertEquals(NOW.plusSeconds(180), second.discussionDeadline());
        assertEquals(
                NOW.plus(HandleDiscussionReadyUseCase.DISCUSSION_MAX), second.discussionDeadline());
    }

    @Test
    void rejectsNeitherReadyNorExtension() {
        aggregates.put(inDiscussion());
        assertThrows(
                StateConflictException.class,
                () -> useCase.handle(
                        new DiscussionReadyCommand(
                                battleId, 1, false, false, UUID.randomUUID(), 0L),
                        actor(accountA)));
    }

    @Test
    void rejectsOutsideDiscussion() {
        aggregates.put(activeOnly());
        assertThrows(
                StateConflictException.class,
                () -> useCase.handle(
                        new DiscussionReadyCommand(
                                battleId, 1, true, false, UUID.randomUUID(), 0L),
                        actor(accountA)));
    }

    private BattleAggregate activeOnly() {
        BattleAggregate agg = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                UUID.randomUUID(),
                accountA,
                "Alpha",
                UUID.randomUUID(),
                accountB,
                "Bravo",
                UUID.randomUUID(),
                "battle-rules-v1",
                "peer-score-v1",
                "progression-v1",
                NOW,
                correlation);
        connectAndPrepare(agg);
        return agg;
    }

    private BattleAggregate inDiscussion() {
        BattleAggregate agg = activeOnly();
        walkToDiscussion(agg);
        assertEquals(RoundState.DISCUSSION, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
    }

    private void connectAndPrepare(BattleAggregate agg) {
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, NOW));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        agg.prepareRounds(qs, NOW, correlation);
        agg.pullEvents();
    }

    private void walkToDiscussion(BattleAggregate agg) {
        long seq = agg.sequence();
        UUID turn1 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, turn1));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountA, battleId, UUID.randomUUID(), seq, NOW, 1, turn1));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountB, battleId, UUID.randomUUID(), seq, NOW, 1, accountA, 8));
        seq = agg.sequence();
        UUID turn2 = UUID.randomUUID();
        agg.answerStarted(new AnswerStarted(accountB, battleId, UUID.randomUUID(), seq, NOW, 1, turn2));
        seq = agg.sequence();
        agg.answerCompleted(new AnswerCompleted(accountB, battleId, UUID.randomUUID(), seq, NOW, 1, turn2));
        seq = agg.sequence();
        agg.submitPeerScore(new SubmitPeerScore(
                accountA, battleId, UUID.randomUUID(), seq, NOW, 1, accountB, 7));
        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountA, battleId, UUID.randomUUID(), seq, NOW, 1, FairnessVerdict.FAIR));
        seq = agg.sequence();
        agg.submitFairnessResponse(new SubmitFairnessResponse(
                accountB, battleId, UUID.randomUUID(), seq, NOW, 1, FairnessVerdict.FAIR));
        agg.pullEvents();
    }

    private void seedRound(int n, String state) {
        rounds.create(new BattleRound(
                UUID.randomUUID(),
                battleId,
                n,
                UUID.randomUUID(),
                "A",
                state,
                NOW,
                null,
                null,
                null,
                null,
                NOW.plusSeconds(60),
                null));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static final class InMemoryRounds implements BattleRoundRepository {
        private final Map<UUID, BattleRound> byId = new ConcurrentHashMap<>();

        @Override
        public BattleRound create(BattleRound round) {
            byId.put(round.id(), round);
            return round;
        }

        @Override
        public Optional<BattleRound> findByBattleAndRoundNumber(UUID battleId, int roundNumber) {
            return byId.values().stream()
                    .filter(r -> r.battleId().equals(battleId) && r.roundNumber() == roundNumber)
                    .findFirst();
        }

        @Override
        public List<BattleRound> findBattleRounds(UUID battleId) {
            return byId.values().stream().filter(r -> r.battleId().equals(battleId)).toList();
        }

        @Override
        public boolean transition(
                UUID roundId,
                String expectedState,
                String nextState,
                Instant startedAt,
                Instant completedAt,
                Instant answerDeadline,
                Instant scoreDeadline,
                Instant fairnessDeadline,
                Instant discussionDeadline,
                Instant readinessDeadline) {
            BattleRound current = byId.get(roundId);
            if (current == null || !current.state().equals(expectedState)) {
                return false;
            }
            byId.put(
                    roundId,
                    new BattleRound(
                            current.id(),
                            current.battleId(),
                            current.roundNumber(),
                            current.questionVersionId(),
                            current.firstSpeakerSeat(),
                            nextState,
                            startedAt,
                            completedAt,
                            answerDeadline,
                            scoreDeadline,
                            fairnessDeadline,
                            discussionDeadline,
                            readinessDeadline));
            return true;
        }
    }

    private static final class InMemoryAggregates implements BattleAggregatePort {
        private final Map<UUID, BattleAggregate> byId = new ConcurrentHashMap<>();

        void put(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }

        @Override
        public Optional<BattleAggregate> findById(UUID battleId) {
            return Optional.ofNullable(byId.get(battleId));
        }

        @Override
        public void save(BattleAggregate aggregate) {
            byId.put(aggregate.battleId(), aggregate);
        }
    }
}
