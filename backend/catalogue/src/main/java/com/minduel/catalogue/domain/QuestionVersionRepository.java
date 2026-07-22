package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionVersionRepository {
    QuestionVersion create(QuestionVersion version);

    Optional<QuestionVersion> findById(UUID id);

    Optional<QuestionVersion> findIdentity(UUID questionId, int version, String language);

    List<QuestionVersion> findActiveByLanguage(String language);

    boolean activate(UUID id, String expectedLifecycle, UUID approverId, Instant activatedAt);

    /**
     * Emergency suspension: ACTIVE → SUSPENDED. Historical battle/round references keep the version
     * id; the row is not deleted.
     */
    boolean suspend(UUID id, String expectedLifecycle);
}
