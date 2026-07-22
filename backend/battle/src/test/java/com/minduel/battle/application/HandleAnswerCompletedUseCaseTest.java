package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.HandleAnswerCompletedUseCase.AnswerCompletedCommand;
import com.minduel.battle.application.HandleAnswerCompletedUseCase.AnswerCompletedResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleEvent.AnswerTurnCompleted;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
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

final class HandleAnswerCompletedUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private InMemoryRounds rounds;
    private HandleAnswerCompletedUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID correlation;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        useCase = new HandleAnswerCompletedUseCase(aggregates, rounds, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        correlation = UUID.randomUUID();
    }

    @Test
    void completesFirstTurnOnceAndOpensOpponentScoreEntry() {
        BattleAggregate agg = activeWithFirstAnswerStarted();
        aggregates.put(agg);
        seedRound(1, "ANSWERING");
        long seq = agg.sequence();

        AnswerCompletedResult result = useCase.handle(
                new AnswerCompletedCommand(battleId, 1, UUID.randomUUID(), UUID.randomUUID(), seq),
                actor(accountA));

        assertEquals(ParticipantSeat.A, result.completedSpeakerSeat());
        assertEquals(RoundState.FIRST_SCORE, result.roundState());
        assertEquals(NOW.plus(HandleAnswerCompletedUseCase.SCORE_DEADLINE), result.scoreDeadline());
        assertTrue(result.events().stream().anyMatch(e -> e instanceof AnswerTurnCompleted));

        BattleRound row = rounds.findByBattleAndRoundNumber(battleId, 1).orElseThrow();
        assertEquals("SCORING", row.state());
        assertEquals(result.scoreDeadline(), row.scoreDeadline());
    }

    @Test
    void rejectsNonSpeaker() {
        BattleAggregate agg = activeWithFirstAnswerStarted();
        aggregates.put(agg);
        long seq = agg.sequence();
        assertThrows(
                StateConflictException.class,
                () -> useCase.handle(
                        new AnswerCompletedCommand(
                                battleId, 1, UUID.randomUUID(), UUID.randomUUID(), seq),
                        actor(accountB)));
    }

    @Test
    void rejectsWhenNotInAnswerPhase() {
        BattleAggregate agg = activeRoundPresented();
        aggregates.put(agg);
        long seq = agg.sequence();
        assertThrows(
                StateConflictException.class,
                () -> useCase.handle(
                        new AnswerCompletedCommand(
                                battleId, 1, UUID.randomUUID(), UUID.randomUUID(), seq),
                        actor(accountA)));
    }

    @Test
    void rejectsNonParticipant() {
        aggregates.put(activeWithFirstAnswerStarted());
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.handle(
                        new AnswerCompletedCommand(
                                battleId, 1, UUID.randomUUID(), UUID.randomUUID(), 0L),
                        actor(UUID.randomUUID())));
    }

    private BattleAggregate activeRoundPresented() {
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
        return agg;
    }

    private BattleAggregate activeWithFirstAnswerStarted() {
        BattleAggregate agg = activeRoundPresented();
        long seq = agg.sequence();
        agg.answerStarted(new AnswerStarted(
                accountA, battleId, UUID.randomUUID(), seq, NOW, 1, UUID.randomUUID()));
        agg.pullEvents();
        assertEquals(RoundState.FIRST_ANSWER, agg.currentRoundRuntime().orElseThrow().roundState());
        return agg;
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
                NOW.plusSeconds(90),
                null,
                null,
                null,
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
