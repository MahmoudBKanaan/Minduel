package com.minduel.battle.application.port;

import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.common.outbox.OutboxEvent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Single-transaction boundary for battle command application: optimistic load + state/events +
 * outbox (KB §23.3).
 */
public interface BattleCommandPersistencePort {
    record LoadedBattle(
            BattleAggregate aggregate, Battle snapshot, long optimisticVersion, long sequence) {}

    record CommitCommand(
            Battle beforeSnapshot,
            BattleAggregate afterAggregate,
            List<BattleEvent> domainEvents,
            List<BattleStateEvent> stateEvents,
            List<OutboxEvent> outboxEvents) {
        public CommitCommand {
            domainEvents = List.copyOf(domainEvents);
            stateEvents = List.copyOf(stateEvents);
            outboxEvents = List.copyOf(outboxEvents);
        }
    }

    record CommitResult(boolean applied, int eventsAppended, int outboxEnqueued) {}

    Optional<LoadedBattle> loadWithOptimisticLock(UUID battleId);

    /**
     * Persists aggregate state (optimistic version), appends state events, and inserts outbox rows
     * atomically. Returns {@code applied=false} on optimistic conflict.
     */
    CommitResult commit(CommitCommand command);
}
