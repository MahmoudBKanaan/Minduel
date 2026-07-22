package com.minduel.profile.domain;

import java.util.Optional;
import java.util.UUID;

public interface ParticipantProfileRepository {
    ParticipantProfile create(ParticipantProfile profile);

    ParticipantProfile update(ParticipantProfile profile);

    Optional<ParticipantProfile> findByAccountId(UUID accountId);

    Optional<ParticipantProfile> findByCanonicalAlias(String aliasCanonical);
}
