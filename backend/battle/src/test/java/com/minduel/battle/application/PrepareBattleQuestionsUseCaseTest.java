package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.PrepareBattleQuestionsUseCase.PrepareQuestionsCommand;
import com.minduel.battle.application.PrepareBattleQuestionsUseCase.PrepareQuestionsResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleQuestionPreparationPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class PrepareBattleQuestionsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private FakeQuestions questions;
    private InMemoryRounds rounds;
    private PrepareBattleQuestionsUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID competitionId;
    private UUID correlation;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        questions = new FakeQuestions();
        rounds = new InMemoryRounds();
        useCase = new PrepareBattleQuestionsUseCase(aggregates, questions, rounds, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        competitionId = UUID.randomUUID();
        correlation = UUID.randomUUID();
    }

    @Test
    void persistsTenQuestionsAndCreatesTenPendingRoundRowsBeforeRoundOne() {
        BattleAggregate agg = preparingAggregate();
        aggregates.put(agg);
        questions.next = tenUnique();

        PrepareQuestionsResult result = useCase.prepare(
                new PrepareQuestionsCommand(battleId, UUID.randomUUID()),
                actor(accountA));

        assertEquals(BattleState.ACTIVE, result.state());
        assertEquals(1, result.currentRound());
        assertEquals(10, result.questionVersionIds().size());
        assertEquals(10, result.roundIds().size());
        assertEquals(1, questions.callCount.get());

        List<BattleRound> stored = rounds.findBattleRounds(battleId);
        assertEquals(10, stored.size());
        stored.sort(Comparator.comparingInt(BattleRound::roundNumber));
        for (int i = 0; i < 10; i++) {
            BattleRound r = stored.get(i);
            assertEquals(i + 1, r.roundNumber());
            assertEquals(questions.next.get(i), r.questionVersionId());
            assertEquals("PENDING", r.state());
            assertEquals(
                    ParticipantSeat.firstSpeakerForRound(i + 1).name(), r.firstSpeakerSeat());
        }
        assertEquals(1, result.currentRound());
        assertTrue(result.events().size() >= 1);
    }

    @Test
    void isIdempotentWhenAlreadyActiveWithTenRounds() {
        BattleAggregate agg = preparingAggregate();
        aggregates.put(agg);
        questions.next = tenUnique();
        useCase.prepare(new PrepareQuestionsCommand(battleId, UUID.randomUUID()), actor(accountA));
        int firstCalls = questions.callCount.get();

        PrepareQuestionsResult again = useCase.prepare(
                new PrepareQuestionsCommand(battleId, UUID.randomUUID()), actor(accountB));

        assertEquals(firstCalls, questions.callCount.get());
        assertEquals(BattleState.ACTIVE, again.state());
        assertEquals(10, again.roundIds().size());
        assertTrue(again.events().isEmpty());
    }

    @Test
    void rejectsWhenCompetitionMissing() {
        BattleAggregate random = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                null,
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
        connectBoth(random);
        aggregates.put(random);

        assertThrows(
                StateConflictException.class,
                () -> useCase.prepare(
                        new PrepareQuestionsCommand(battleId, UUID.randomUUID()), actor(accountA)));
    }

    @Test
    void rejectsNonTenOrDuplicateQuestionsFromPort() {
        aggregates.put(preparingAggregate());
        questions.next = List.of(UUID.randomUUID());
        assertThrows(
                StateConflictException.class,
                () -> useCase.prepare(
                        new PrepareQuestionsCommand(battleId, UUID.randomUUID()), actor(accountA)));

        UUID dup = UUID.randomUUID();
        List<UUID> withDup = tenUnique();
        withDup.set(5, withDup.get(0));
        questions.next = withDup;
        // need fresh aggregate/rounds because previous may have partially failed before persist
        battleId = UUID.randomUUID();
        aggregates = new InMemoryAggregates();
        rounds = new InMemoryRounds();
        useCase = new PrepareBattleQuestionsUseCase(aggregates, questions, rounds, CLOCK);
        aggregates.put(preparingAggregate());
        questions.next = withDup;
        assertThrows(
                StateConflictException.class,
                () -> useCase.prepare(
                        new PrepareQuestionsCommand(battleId, UUID.randomUUID()), actor(accountA)));
    }

    @Test
    void rejectsNonParticipant() {
        aggregates.put(preparingAggregate());
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.prepare(
                        new PrepareQuestionsCommand(battleId, UUID.randomUUID()),
                        actor(UUID.randomUUID())));
    }

    private BattleAggregate preparingAggregate() {
        BattleAggregate agg = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                competitionId,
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
        connectBoth(agg);
        assertEquals(BattleState.PREPARING_ROUNDS, agg.state());
        return agg;
    }

    private void connectBoth(BattleAggregate agg) {
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, NOW));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, NOW));
        agg.pullEvents();
    }

    private static List<UUID> tenUnique() {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ids.add(UUID.randomUUID());
        }
        return ids;
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static final class FakeQuestions implements BattleQuestionPreparationPort {
        final AtomicInteger callCount = new AtomicInteger();
        List<UUID> next = List.of();

        @Override
        public List<UUID> prepareTenQuestionVersions(
                UUID battleId,
                UUID competitionVersionId,
                String language,
                UUID accountAId,
                UUID accountBId) {
            callCount.incrementAndGet();
            return List.copyOf(next);
        }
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
