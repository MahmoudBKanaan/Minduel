package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.battle.domain.BattleStateEventRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BattleStateEventRepositoryAdapter implements BattleStateEventRepository {
    private final SpringDataBattleStateEventRepository events;

    BattleStateEventRepositoryAdapter(SpringDataBattleStateEventRepository events) {
        this.events = events;
    }

    @Override
    @Transactional
    public BattleStateEvent append(BattleStateEvent event) {
        return toDomain(events.saveAndFlush(new BattleStateEventEntity(
                event.id(),
                event.battleId(),
                event.sequence(),
                event.eventType(),
                event.payloadJson(),
                event.occurredAt(),
                event.correlationId())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BattleStateEvent> findByBattleAndSequence(UUID battleId, long sequence) {
        return events.findByBattleIdAndSequence(battleId, sequence).map(BattleStateEventRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BattleStateEvent> replayAfter(UUID battleId, long sequenceExclusive) {
        return events.findByBattleIdAndSequenceGreaterThanOrderBySequenceAsc(battleId, sequenceExclusive).stream()
                .map(BattleStateEventRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<BattleStateEvent> findByCorrelationId(UUID correlationId) {
        return events.findByCorrelationIdOrderByOccurredAtAsc(correlationId).stream()
                .map(BattleStateEventRepositoryAdapter::toDomain)
                .toList();
    }

    private static BattleStateEvent toDomain(BattleStateEventEntity entity) {
        return new BattleStateEvent(
                entity.getId(),
                entity.getBattleId(),
                entity.getSequence(),
                entity.getEventType(),
                entity.getPayloadJson(),
                entity.getOccurredAt(),
                entity.getCorrelationId());
    }
}
