package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.PeerScore;
import com.minduel.battle.domain.PeerScoreRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PeerScoreRepositoryAdapter implements PeerScoreRepository {
    private final SpringDataPeerScoreRepository scores;

    PeerScoreRepositoryAdapter(SpringDataPeerScoreRepository scores) {
        this.scores = scores;
    }

    @Override
    @Transactional
    public PeerScore submit(PeerScore score) {
        return toDomain(scores.saveAndFlush(new PeerScoreEntity(
                score.id(),
                score.battleId(),
                score.battleRoundId(),
                score.answerTurnId(),
                score.scorerParticipantId(),
                score.recipientParticipantId(),
                score.score(),
                score.clientCommandId(),
                score.submittedAt(),
                score.lockedAt(),
                score.revealedAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PeerScore> findByClientCommandId(UUID clientCommandId) {
        return scores.findByClientCommandId(clientCommandId).map(PeerScoreRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PeerScore> findByRoundAndScorer(UUID battleId, UUID battleRoundId, UUID scorerParticipantId) {
        return scores.findByBattleIdAndBattleRoundIdAndScorerParticipantId(battleId, battleRoundId, scorerParticipantId)
                .map(PeerScoreRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PeerScore> findRecipientScores(UUID recipientParticipantId, UUID battleRoundId) {
        return scores
                .findByRecipientParticipantIdAndBattleRoundIdOrderBySubmittedAtAsc(
                        recipientParticipantId, battleRoundId)
                .stream()
                .map(PeerScoreRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean reveal(UUID scoreId, Instant revealedAt) {
        return scores.revealIfHidden(scoreId, revealedAt) == 1;
    }

    private static PeerScore toDomain(PeerScoreEntity entity) {
        return new PeerScore(
                entity.getId(),
                entity.getBattleId(),
                entity.getBattleRoundId(),
                entity.getAnswerTurnId(),
                entity.getScorerParticipantId(),
                entity.getRecipientParticipantId(),
                entity.getScore(),
                entity.getClientCommandId(),
                entity.getSubmittedAt(),
                entity.getLockedAt(),
                entity.getRevealedAt());
    }
}
