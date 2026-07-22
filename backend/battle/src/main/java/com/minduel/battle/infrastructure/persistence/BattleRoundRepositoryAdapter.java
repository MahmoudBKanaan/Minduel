package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BattleRoundRepositoryAdapter implements BattleRoundRepository {
    private final SpringDataBattleRoundRepository rounds;

    BattleRoundRepositoryAdapter(SpringDataBattleRoundRepository rounds) {
        this.rounds = rounds;
    }

    @Override
    @Transactional
    public BattleRound create(BattleRound round) {
        return toDomain(rounds.saveAndFlush(toEntity(round)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BattleRound> findByBattleAndRoundNumber(UUID battleId, int roundNumber) {
        return rounds.findByBattleIdAndRoundNumber(battleId, roundNumber).map(BattleRoundRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BattleRound> findBattleRounds(UUID battleId) {
        return rounds.findByBattleIdOrderByRoundNumberAsc(battleId).stream()
                .map(BattleRoundRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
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
        return rounds.transitionIfCurrent(
                        roundId,
                        expectedState,
                        nextState,
                        startedAt,
                        completedAt,
                        answerDeadline,
                        scoreDeadline,
                        fairnessDeadline,
                        discussionDeadline,
                        readinessDeadline)
                == 1;
    }

    private static BattleRoundEntity toEntity(BattleRound round) {
        return new BattleRoundEntity(
                round.id(),
                round.battleId(),
                round.roundNumber(),
                round.questionVersionId(),
                round.firstSpeakerSeat(),
                round.state(),
                round.startedAt(),
                round.completedAt(),
                round.answerDeadline(),
                round.scoreDeadline(),
                round.fairnessDeadline(),
                round.discussionDeadline(),
                round.readinessDeadline());
    }

    private static BattleRound toDomain(BattleRoundEntity entity) {
        return new BattleRound(
                entity.getId(),
                entity.getBattleId(),
                entity.getRoundNumber(),
                entity.getQuestionVersionId(),
                entity.getFirstSpeakerSeat(),
                entity.getState(),
                entity.getStartedAt(),
                entity.getCompletedAt(),
                entity.getAnswerDeadline(),
                entity.getScoreDeadline(),
                entity.getFairnessDeadline(),
                entity.getDiscussionDeadline(),
                entity.getReadinessDeadline());
    }
}
