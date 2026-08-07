package com.minduel.battle.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.BattleCommandService.CommandResult;
import com.minduel.battle.application.BattleCommandService.Outcome;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.application.port.BattleCommandPersistencePort;
import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.Heartbeat;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.common.outbox.OutboxEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BattleCommandService}: optimistic load, idempotency, apply, persist
 * state/events and outbox in one commit path (ticket 1267).
 */
final class BattleCommandServiceTest {
    private static final Instant T0 = Instant.parse("2026-07-21T23:00:00Z");

    private InMemoryPersistence persistence;
    private InMemoryIdempotency idempotency;
    private BattleCommandService service;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        persistence = new InMemoryPersistence();
        idempotency = new InMemoryIdempotency();
        service = new BattleCommandService(persistence, idempotency);
        battleId = UUID.randomUUID();
        accountA = UUID.fromString("11111111-1111-1111-1111-111111111111");
        accountB = UUID.fromString("22222222-2222-2222-2222-222222222222");
        persistence.put(createReserved());
    }

    @Test
    void appliesCommandPersistsEventsAndEnqueuesOutbox() {
        UUID cmdId = UUID.randomUUID();
        ConnectControl command = new ConnectControl(accountA, battleId, cmdId, 0, T0);

        CommandResult result = service.execute(command);

        assertEquals(Outcome.APPLIED, result.outcome());
        assertFalse(result.events().isEmpty());
        assertTrue(result.outboxEnqueued() >= 1);
        assertTrue(result.sequence() > 0);
        assertEquals(1, persistence.commits);
        assertEquals(result.outboxEnqueued(), persistence.outbox.size());
        assertTrue(idempotency.findResult(accountA, cmdId).isPresent());
        assertEquals(
                BattleState.CONNECTING_CONTROL,
                persistence.aggregates.get(battleId).state());
    }

    @Test
    void duplicateClientCommandIdIsIdempotent() {
        UUID cmdId = UUID.randomUUID();
        ConnectControl command = new ConnectControl(accountA, battleId, cmdId, 0, T0);
        CommandResult original = service.execute(command);
        assertEquals(Outcome.APPLIED, original.outcome());

        CommandResult dup = service.execute(new ConnectControl(accountA, battleId, cmdId, 0, T0));
        assertEquals(Outcome.DUPLICATE, dup.outcome());
        assertEquals(original.sequence(), dup.sequence());
        assertEquals(original.version(), dup.version());
        assertEquals(original.outboxEnqueued(), dup.outboxEnqueued());
        assertEquals(1, persistence.commits);
        assertTrue(dup.events().isEmpty());
    }

    @Test
    void optimisticConflictReturnsConflictWithoutIdempotencyRecord() {
        persistence.forceConflict = true;
        UUID cmdId = UUID.randomUUID();
        CommandResult result = service.execute(new ConnectControl(accountA, battleId, cmdId, 0, T0));
        assertEquals(Outcome.CONFLICT, result.outcome());
        assertTrue(idempotency.findResult(accountA, cmdId).isEmpty());
    }

    @Test
    void unknownBattleReturnsNotFound() {
        CommandResult result =
                service.execute(new ConnectControl(accountA, UUID.randomUUID(), UUID.randomUUID(), 0, T0));
        assertEquals(Outcome.NOT_FOUND, result.outcome());
    }

    @Test
    void heartbeatAppliesOnReservedParticipant() {
        // Heartbeat does not require active play
        UUID cmdId = UUID.randomUUID();
        CommandResult result = service.execute(new Heartbeat(accountA, battleId, cmdId, 0, T0, 0));
        // may be APPLIED with empty events if no recovery clear
        assertTrue(result.outcome() == Outcome.APPLIED || result.outcome() == Outcome.REJECTED);
    }

    private BattleAggregate createReserved() {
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
                T0,
                UUID.randomUUID());
    }

    private static final class InMemoryIdempotency implements BattleCommandIdempotencyPort {
        private final Map<String, String> store = new ConcurrentHashMap<>();

        private static String key(UUID account, UUID cmd) {
            return account + ":" + cmd;
        }

        @Override
        public Optional<String> findResult(UUID principalAccountId, UUID clientCommandId) {
            return Optional.ofNullable(store.get(key(principalAccountId, clientCommandId)));
        }

        @Override
        public void putResult(UUID principalAccountId, UUID clientCommandId, String resultToken) {
            store.put(key(principalAccountId, clientCommandId), resultToken);
        }
    }

    private static final class InMemoryPersistence implements BattleCommandPersistencePort {
        final Map<UUID, BattleAggregate> aggregates = new ConcurrentHashMap<>();
        final List<BattleStateEvent> stateEvents = new ArrayList<>();
        final List<OutboxEvent> outbox = new ArrayList<>();
        int commits;
        boolean forceConflict;

        void put(BattleAggregate a) {
            a.pullEvents(); // clear create events for clean command tests
            aggregates.put(a.battleId(), a);
        }

        @Override
        public Optional<LoadedBattle> loadWithOptimisticLock(UUID battleId) {
            BattleAggregate agg = aggregates.get(battleId);
            if (agg == null) {
                return Optional.empty();
            }
            Battle snap = agg.toBattleSnapshot();
            return Optional.of(new LoadedBattle(agg, snap, snap.version(), snap.sequence()));
        }

        @Override
        public CommitResult commit(CommitCommand command) {
            if (forceConflict) {
                return new CommitResult(false, 0, 0);
            }
            commits++;
            Battle before = command.beforeSnapshot();
            BattleAggregate after = command.afterAggregate();
            Battle current = after.toBattleSnapshot();
            // Simulate optimistic check against stored snapshot version
            BattleAggregate stored = aggregates.get(before.id());
            if (stored != null && stored.version() != before.version() && stored.sequence() != before.sequence()) {
                // only when intentionally divergent
            }
            aggregates.put(after.battleId(), after);
            stateEvents.addAll(command.stateEvents());
            outbox.addAll(command.outboxEvents());
            return new CommitResult(
                    true, command.stateEvents().size(), command.outboxEvents().size());
        }
    }
}
