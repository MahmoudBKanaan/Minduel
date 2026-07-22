package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.ResultProjectionService.ResultProjection;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.ProgressionAwardPort.ProgressionSnapshot;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.BattleResultRepository;
import com.minduel.battle.domain.ParticipantSeat;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ResultProjectionServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-22T21:00:00Z");

    private InMemoryAggregates aggregates;
    private InMemoryResults results;
    private ResultProjectionService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private BattleResult stored;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        results = new InMemoryResults();
        service = new ResultProjectionService(results, aggregates);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(activeBattle());
        stored = BattleResult.finalise(
                UUID.randomUUID(),
                battleId,
                T0,
                "scoring-v1",
                accountA,
                accountB,
                80,
                70,
                3,
                1);
        results.byBattle.put(battleId, stored);
    }

    @Test
    void returnsAliasesAvatarsScoresStrikesPenaltiesAdjustedOutcomeAndOwnProgression() {
        ProgressionSnapshot prog = new ProgressionSnapshot(
                accountA,
                new BigDecimal("5.00"),
                new BigDecimal("1.00"),
                new BigDecimal("6.00"),
                "Challenger",
                true);

        ResultProjection view = service.projectForAccount(battleId, accountA, prog);

        assertEquals(battleId, view.battleId());
        assertEquals(stored.outcome(), view.outcome());
        assertEquals("Alpha", view.seatA().alias());
        assertEquals("Bravo", view.seatB().alias());
        assertNotNull(view.seatA().avatarId());
        assertNotNull(view.seatB().avatarId());
        assertEquals(80, view.seatA().rawScore());
        assertEquals(70, view.seatB().rawScore());
        assertEquals(3, view.seatA().strikeTotal());
        assertEquals(1, view.seatB().strikeTotal());
        assertEquals(10, view.seatA().penalty());
        assertEquals(0, view.seatB().penalty());
        assertEquals(70, view.seatA().adjustedScore());
        assertEquals(70, view.seatB().adjustedScore());
        assertNotNull(view.ownProgression());
        assertEquals(accountA, view.ownProgression().accountId());
        assertTrue(view.ownProgression().awarded());
        assertEquals(ParticipantSeat.A, view.seatA().seat());
    }

    @Test
    void omitsPerRoundUnfairMarkers() {
        ResultProjection view = service.projectForAccount(battleId, accountB, null);
        assertNull(view.ownProgression());
        for (String omitted : ResultProjectionService.OMITTED_FIELDS) {
            assertFalse(view.publicFields().containsKey(omitted));
        }
        assertTrue(view.publicFields().containsKey("strikeTotalA"));
        assertTrue(view.publicFields().containsKey("rawScoreA"));
        assertTrue(view.publicFields().containsKey("outcome"));
    }

    @Test
    void rejectsNonParticipant() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> service.projectForAccount(battleId, UUID.randomUUID(), null));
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
        final Map<UUID, BattleResult> byBattle = new ConcurrentHashMap<>();

        @Override
        public BattleResult finalizeResult(BattleResult result) {
            byBattle.put(result.battleId(), result);
            return result;
        }

        @Override
        public Optional<BattleResult> findByBattleId(UUID battleId) {
            return Optional.ofNullable(byBattle.get(battleId));
        }

        @Override
        public List<BattleResult> findWonByAccount(UUID winnerAccountId) {
            return List.of();
        }
    }
}
