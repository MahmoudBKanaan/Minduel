package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.FinaliseBattleUseCase.FinaliseCommand;
import com.minduel.battle.application.FinaliseBattleUseCase.FinaliseResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.ProgressionAwardPort;
import com.minduel.battle.application.port.ProgressionAwardPort.ProgressionSnapshot;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.BattleResultRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class FinaliseBattleUseCaseTest {
    private static final Instant T0 = Instant.parse("2026-07-22T21:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private InMemoryResults results;
    private RecordingProgression progression;
    private FinaliseBattleUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        results = new InMemoryResults();
        progression = new RecordingProgression();
        useCase = new FinaliseBattleUseCase(
                aggregates, results, new BattleResultCalculator(), progression, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeBattle());
    }

    @Test
    void calculatesOncePersistsImmutableResultRevealsStrikesAndAwardsProgression() {
        FinaliseResult result = useCase.finalise(new FinaliseCommand(
                battleId,
                ten(8),
                ten(6),
                3,
                1,
                "scoring-v1",
                "progression-v1"));

        assertFalse(result.alreadyFinalised());
        assertNotNull(result.battleResult());
        assertEquals(1, results.finalizeCalls.get());
        assertEquals(3, result.revealedStrikesSeatA());
        assertEquals(1, result.revealedStrikesSeatB());
        assertEquals(10, result.battleResult().accountAPenaltyPoints());
        assertTrue(result.progressionSeatA().awarded() || result.progressionSeatB().awarded());
        assertEquals(2, progression.calls.get());

        // Second call is idempotent — no double result / progression side effects beyond first
        FinaliseResult again = useCase.finalise(new FinaliseCommand(
                battleId,
                ten(8),
                ten(6),
                3,
                1,
                "scoring-v1",
                "progression-v1"));
        assertTrue(again.alreadyFinalised());
        assertEquals(1, results.finalizeCalls.get());
        assertEquals(result.battleResult().id(), again.battleResult().id());
    }

    @Test
    void winnerReceivesProgressionLoserDoesNot() {
        FinaliseResult result = useCase.finalise(new FinaliseCommand(
                battleId, ten(9), ten(5), 0, 0, "scoring-v1", "progression-v1"));
        assertEquals(accountA, result.battleResult().winnerAccountId());
        assertTrue(result.progressionSeatA().awarded());
        assertFalse(result.progressionSeatB().awarded());
        assertEquals(0, result.progressionSeatB().amountAwarded().compareTo(BigDecimal.ZERO));
    }

    private BattleAggregate activeBattle() {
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
                T0,
                UUID.randomUUID());
        agg.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        agg.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        List<UUID> qs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            qs.add(UUID.randomUUID());
        }
        agg.prepareRounds(qs, T0, UUID.randomUUID());
        agg.pullEvents();
        return agg;
    }

    private static List<Integer> ten(int score) {
        List<Integer> list = new ArrayList<>(10);
        for (int i = 0; i < 10; i++) {
            list.add(score);
        }
        return list;
    }

    private static final class InMemoryAggregates implements BattleAggregatePort {
        private final Map<UUID, BattleAggregate> byId = new ConcurrentHashMap<>();

        void put(BattleAggregate a) {
            byId.put(a.battleId(), a);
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

    private static final class InMemoryResults implements BattleResultRepository {
        private final Map<UUID, BattleResult> byBattle = new ConcurrentHashMap<>();
        final AtomicInteger finalizeCalls = new AtomicInteger();

        @Override
        public BattleResult finalizeResult(BattleResult result) {
            finalizeCalls.incrementAndGet();
            byBattle.put(result.battleId(), result);
            return result;
        }

        @Override
        public Optional<BattleResult> findByBattleId(UUID battleId) {
            return Optional.ofNullable(byBattle.get(battleId));
        }

        @Override
        public List<BattleResult> findWonByAccount(UUID winnerAccountId) {
            return byBattle.values().stream()
                    .filter(r -> winnerAccountId.equals(r.winnerAccountId()))
                    .toList();
        }
    }

    private static final class RecordingProgression implements ProgressionAwardPort {
        final AtomicInteger calls = new AtomicInteger();

        @Override
        public ProgressionSnapshot awardIfWinner(
                UUID battleId, UUID accountId, boolean isWinner, String progressionRuleVersion) {
            calls.incrementAndGet();
            BigDecimal prev = new BigDecimal("10.00");
            BigDecimal amount = isWinner ? new BigDecimal("1.00") : BigDecimal.ZERO;
            return new ProgressionSnapshot(
                    accountId,
                    prev,
                    amount,
                    prev.add(amount),
                    isWinner ? "Challenger" : "Spectator",
                    isWinner);
        }
    }
}
