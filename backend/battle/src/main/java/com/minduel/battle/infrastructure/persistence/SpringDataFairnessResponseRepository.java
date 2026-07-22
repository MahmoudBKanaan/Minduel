package com.minduel.battle.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal persistence mechanism; domain callers use FairnessResponseRepository. */
interface SpringDataFairnessResponseRepository extends Repository<FairnessResponseEntity, UUID> {
    FairnessResponseEntity saveAndFlush(FairnessResponseEntity response);

    Optional<FairnessResponseEntity> findByPeerScoreId(UUID peerScoreId);

    Optional<FairnessResponseEntity> findByClientCommandId(UUID clientCommandId);

    List<FairnessResponseEntity> findByRecipientParticipantIdOrderBySubmittedAtDesc(UUID recipientParticipantId);
}
