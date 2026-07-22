package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CompetitionVersionRepository {
    CompetitionVersion create(CompetitionVersion version);

    Optional<CompetitionVersion> findById(UUID id);

    Optional<CompetitionVersion> findIdentity(UUID competitionId, int version, String language);

    List<CompetitionVersion> findActiveByLanguage(String language);

    boolean activate(
            UUID id,
            String expectedLifecycle,
            UUID approverId,
            Instant activatedAt);

    /**
     * Emergency suspension: ACTIVE → SUSPENDED. Historical battle references keep the version id;
     * the row is not deleted.
     */
    boolean suspend(UUID id, String expectedLifecycle);
}
