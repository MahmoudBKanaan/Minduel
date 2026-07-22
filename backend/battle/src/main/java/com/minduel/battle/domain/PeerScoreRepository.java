package com.minduel.battle.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PeerScoreRepository {
    PeerScore submit(PeerScore score);

    Optional<PeerScore> findByClientCommandId(UUID clientCommandId);

    Optional<PeerScore> findByRoundAndScorer(UUID battleId, UUID battleRoundId, UUID scorerParticipantId);

    List<PeerScore> findRecipientScores(UUID recipientParticipantId, UUID battleRoundId);

    boolean reveal(UUID scoreId, Instant revealedAt);
}
