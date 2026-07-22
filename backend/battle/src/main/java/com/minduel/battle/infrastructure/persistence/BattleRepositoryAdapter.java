package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleRepository;
import com.minduel.battle.domain.BattleStateEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Battle persistence adapter (KB §23.2–23.3).
 *
 * <p>Supports simple battle CRUD/transitions and a single-transaction aggregate write path:
 * optimistic-lock state update plus append-only state events.
 */
@Repository
public class BattleRepositoryAdapter implements BattleRepository {
    private final SpringDataBattleRepository battles;
    private final SpringDataBattleStateEventRepository stateEvents;

    /**
     * {@code stateEvents} is optional only for narrow unit tests that exercise {@link BattleRepository}
     * alone; {@link #persistAggregateState} requires a non-null event store.
     */
    @Autowired
    public BattleRepositoryAdapter(
            SpringDataBattleRepository battles,
            @Autowired(required = false) SpringDataBattleStateEventRepository stateEvents) {
        this.battles = Objects.requireNonNull(battles, "battles");
        this.stateEvents = stateEvents;
    }

    /** Package-visible for pure unit tests without Spring. */
    BattleRepositoryAdapter(SpringDataBattleRepository battles) {
        this(battles, null);
    }

    @Override
    @Transactional
    public Battle create(Battle battle) {
        return toDomain(battles.saveAndFlush(new BattleEntity(
                battle.id(),
                battle.matchReservationId(),
                battle.language(),
                battle.competitionVersionId(),
                battle.state(),
                battle.currentRound(),
                battle.sequence(),
                battle.version(),
                battle.battleRuleVersion(),
                battle.scoringRuleVersion(),
                battle.progressionRuleVersion(),
                battle.createdAt(),
                battle.startedAt(),
                battle.completedAt(),
                battle.terminationReason())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Battle> findById(UUID id) {
        return battles.findById(id).map(BattleRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Battle> findByMatchReservation(UUID matchReservationId) {
        return battles.findByMatchReservationId(matchReservationId).map(BattleRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean transition(
            UUID id,
            long expectedVersion,
            long expectedSequence,
            String expectedState,
            String nextState,
            int currentRound,
            long nextSequence,
            Instant startedAt,
            Instant completedAt,
            String terminationReason) {
        return battles.transitionIfCurrent(
                        id,
                        expectedVersion,
                        expectedSequence,
                        expectedState,
                        nextState,
                        currentRound,
                        nextSequence,
                        startedAt,
                        completedAt,
                        terminationReason)
                == 1;
    }

    /**
     * Loads the battle row for an aggregate command. Callers must re-check {@link Battle#version()}
     * before {@link #persistAggregateState}.
     */
    @Transactional(readOnly = true)
    public Optional<Battle> loadWithOptimisticToken(UUID battleId) {
        return findById(battleId);
    }

    public record AggregatePersistCommand(
            UUID battleId,
            long expectedVersion,
            long expectedSequence,
            String expectedState,
            String nextState,
            int currentRound,
            long nextSequence,
            Instant startedAt,
            Instant completedAt,
            String terminationReason,
            List<BattleStateEvent> eventsToAppend) {
        public AggregatePersistCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(expectedState, "expectedState");
            Objects.requireNonNull(nextState, "nextState");
            eventsToAppend = List.copyOf(Objects.requireNonNull(eventsToAppend, "eventsToAppend"));
        }
    }

    public record AggregatePersistResult(boolean applied, int eventsAppended, long nextSequence) {}

    /**
     * In one transaction: optimistic-lock state transition and append state events. If the version /
     * sequence / state token does not match, no events are written and the method returns {@code
     * applied=false}.
     */
    @Transactional
    public AggregatePersistResult persistAggregateState(AggregatePersistCommand command) {
        Objects.requireNonNull(command, "command");
        requireStateEvents();
        boolean locked = transition(
                command.battleId(),
                command.expectedVersion(),
                command.expectedSequence(),
                command.expectedState(),
                command.nextState(),
                command.currentRound(),
                command.nextSequence(),
                command.startedAt(),
                command.completedAt(),
                command.terminationReason());
        if (!locked) {
            return new AggregatePersistResult(false, 0, command.expectedSequence());
        }
        int appended = 0;
        for (BattleStateEvent event : command.eventsToAppend()) {
            if (!event.battleId().equals(command.battleId())) {
                throw new IllegalArgumentException("event battleId mismatch");
            }
            stateEvents.saveAndFlush(new BattleStateEventEntity(
                    event.id(),
                    event.battleId(),
                    event.sequence(),
                    event.eventType(),
                    event.payloadJson(),
                    event.occurredAt(),
                    event.correlationId()));
            appended++;
        }
        return new AggregatePersistResult(true, appended, command.nextSequence());
    }

    /**
     * Convenience: map domain {@link BattleEvent}s into durable {@link BattleStateEvent} rows and
     * persist with optimistic lock in one transaction.
     */
    @Transactional
    public AggregatePersistResult persistFromDomainEvents(
            Battle before,
            Battle after,
            List<BattleEvent> domainEvents,
            String payloadJsonForAll) {
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
        Objects.requireNonNull(domainEvents, "domainEvents");
        String payload = payloadJsonForAll == null ? "{\"type\":\"domain\"}" : payloadJsonForAll;
        if (!payload.stripLeading().startsWith("{")) {
            throw new IllegalArgumentException("payload must be JSON object");
        }
        List<BattleStateEvent> rows = new ArrayList<>(domainEvents.size());
        for (BattleEvent e : domainEvents) {
            rows.add(new BattleStateEvent(
                    e.eventId(),
                    e.battleId(),
                    e.sequence(),
                    e.eventType(),
                    payload,
                    e.occurredAt(),
                    e.correlationId()));
        }
        return persistAggregateState(new AggregatePersistCommand(
                after.id(),
                before.version(),
                before.sequence(),
                before.state(),
                after.state(),
                after.currentRound(),
                after.sequence(),
                after.startedAt(),
                after.completedAt(),
                after.terminationReason(),
                rows));
    }

    private void requireStateEvents() {
        if (stateEvents == null) {
            throw new IllegalStateException("Battle state event repository is not configured");
        }
    }

    private static Battle toDomain(BattleEntity entity) {
        return new Battle(
                entity.getId(),
                entity.getMatchReservationId(),
                entity.getLanguage(),
                entity.getCompetitionVersionId(),
                entity.getState(),
                entity.getCurrentRound(),
                entity.getSequence(),
                entity.getVersion(),
                entity.getBattleRuleVersion(),
                entity.getScoringRuleVersion(),
                entity.getProgressionRuleVersion(),
                entity.getCreatedAt(),
                entity.getStartedAt(),
                entity.getCompletedAt(),
                entity.getTerminationReason());
    }
}
