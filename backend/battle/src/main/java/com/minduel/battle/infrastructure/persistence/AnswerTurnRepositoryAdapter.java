package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.AnswerTurn;
import com.minduel.battle.domain.AnswerTurnRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AnswerTurnRepositoryAdapter implements AnswerTurnRepository {
    private final SpringDataAnswerTurnRepository turns;

    AnswerTurnRepositoryAdapter(SpringDataAnswerTurnRepository turns) {
        this.turns = turns;
    }

    @Override
    @Transactional
    public AnswerTurn create(AnswerTurn turn) {
        return toDomain(turns.saveAndFlush(new AnswerTurnEntity(
                turn.id(),
                turn.battleRoundId(),
                turn.speakerParticipantId(),
                turn.ordinal(),
                turn.state(),
                turn.startedAt(),
                turn.completedAt(),
                turn.timedOut())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AnswerTurn> findByRoundAndOrdinal(UUID battleRoundId, short ordinal) {
        return turns.findByBattleRoundIdAndOrdinal(battleRoundId, ordinal).map(AnswerTurnRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AnswerTurn> findRoundTurns(UUID battleRoundId) {
        return turns.findByBattleRoundIdOrderByOrdinalAsc(battleRoundId).stream()
                .map(AnswerTurnRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean transition(
            UUID turnId,
            String expectedState,
            String nextState,
            Instant startedAt,
            Instant completedAt,
            boolean timedOut) {
        return turns.transitionIfCurrent(turnId, expectedState, nextState, startedAt, completedAt, timedOut) == 1;
    }

    private static AnswerTurn toDomain(AnswerTurnEntity entity) {
        return new AnswerTurn(
                entity.getId(),
                entity.getBattleRoundId(),
                entity.getSpeakerParticipantId(),
                entity.getOrdinal(),
                entity.getState(),
                entity.getStartedAt(),
                entity.getCompletedAt(),
                entity.isTimedOut());
    }
}
