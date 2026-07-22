package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.LeaveBattleUseCase.LeaveCommand;
import com.minduel.battle.application.LeaveBattleUseCase.LeaveResult;
import com.minduel.battle.application.LeaveBattleUseCase.ReportContext;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.LeaveReason;
import com.minduel.battle.domain.BattleEvent.BattleTerminated;
import com.minduel.battle.domain.BattleEvent.ParticipantLeft;
import com.minduel.battle.domain.BattleState;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class LeaveBattleUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-21T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private LeaveBattleUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        useCase = new LeaveBattleUseCase(aggregates, CLOCK);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        aggregates.put(reservedBattle());
    }

    @Test
    void immediateUnilateralLeaveTerminatesAndForfeitsOnUserLeft() {
        LeaveResult result = useCase.leave(
                new LeaveCommand(
                        battleId,
                        LeaveReason.USER_LEFT,
                        false,
                        null,
                        null,
                        UUID.randomUUID(),
                        0L),
                actor(accountA));

        assertEquals(BattleState.TERMINATED, result.state());
        assertTrue(result.forfeited());
        assertEquals(LeaveReason.USER_LEFT, result.reason());
        assertTrue(result.events().stream().anyMatch(e -> e instanceof ParticipantLeft));
        assertTrue(result.events().stream().anyMatch(e -> e instanceof BattleTerminated));
        assertTrue(result.terminationReason().contains("FORFEIT")
                || result.terminationReason().contains("USER_LEFT"));
    }

    @Test
    void safetyLeaveTerminatesAndRetainsReportContext() {
        LeaveResult result = useCase.leave(
                new LeaveCommand(
                        battleId,
                        LeaveReason.SAFETY,
                        true,
                        "HARASSMENT",
                        "optional notes",
                        UUID.randomUUID(),
                        0L),
                actor(accountA));

        assertEquals(BattleState.TERMINATED, result.state());
        assertFalse(result.forfeited());
        assertTrue(result.reportIntent());
        ReportContext ctx = result.reportContext();
        assertEquals(battleId, ctx.battleId());
        assertEquals(accountA, ctx.leaverAccountId());
        assertEquals("HARASSMENT", ctx.reportReasonCode());
        assertEquals("optional notes", ctx.reportNotes());
        assertEquals(NOW, ctx.leftAt());
        assertEquals(BattleState.RESERVED, ctx.stateAtLeave());

        assertTrue(useCase.reportContext(battleId).isPresent());
        assertEquals(ctx, useCase.reportContext(battleId).orElseThrow());
    }

    @Test
    void rejectsNonParticipant() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.leave(
                        new LeaveCommand(
                                battleId,
                                LeaveReason.USER_LEFT,
                                false,
                                null,
                                null,
                                UUID.randomUUID(),
                                0L),
                        actor(UUID.randomUUID())));
    }

    @Test
    void rejectsUnauthenticated() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.leave(
                        new LeaveCommand(
                                battleId,
                                LeaveReason.USER_LEFT,
                                false,
                                null,
                                null,
                                UUID.randomUUID(),
                                0L),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1")));
    }

    private BattleAggregate reservedBattle() {
        return BattleAggregate.createFromAcceptedMatch(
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
                UUID.randomUUID());
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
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
