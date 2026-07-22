package com.minduel.battle.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FairnessResponseRepository {
    FairnessResponse record(FairnessResponse response);

    Optional<FairnessResponse> findByPeerScoreId(UUID peerScoreId);

    Optional<FairnessResponse> findByClientCommandId(UUID clientCommandId);

    List<FairnessResponse> findParticipantResponses(UUID recipientParticipantId);
}
