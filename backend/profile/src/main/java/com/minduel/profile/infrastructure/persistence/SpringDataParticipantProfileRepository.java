package com.minduel.profile.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal profile persistence mechanism; domain callers use ParticipantProfileRepository. */
interface SpringDataParticipantProfileRepository extends Repository<ParticipantProfileEntity, UUID> {
    ParticipantProfileEntity saveAndFlush(ParticipantProfileEntity profile);

    Optional<ParticipantProfileEntity> findByAccountId(UUID accountId);

    Optional<ParticipantProfileEntity> findByAliasCanonical(String aliasCanonical);
}
