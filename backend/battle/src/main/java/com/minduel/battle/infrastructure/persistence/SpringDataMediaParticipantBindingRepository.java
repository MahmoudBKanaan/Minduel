package com.minduel.battle.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

interface SpringDataMediaParticipantBindingRepository
        extends Repository<MediaParticipantBindingEntity, MediaParticipantBindingEntity.Key> {
    Optional<MediaParticipantBindingEntity> findByBattleIdAndAccountId(UUID battleId, UUID accountId);

    Optional<MediaParticipantBindingEntity> findByParticipantIdentity(String participantIdentity);

    MediaParticipantBindingEntity saveAndFlush(MediaParticipantBindingEntity binding);
}
