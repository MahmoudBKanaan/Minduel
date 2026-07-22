package com.minduel.catalogue.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Append-only record that a participant encountered a question in a battle. */
public record QuestionExposure(
        UUID id, UUID accountId, UUID questionVersionId, UUID battleId, Instant exposedAt) {
    public QuestionExposure {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(questionVersionId, "questionVersionId");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(exposedAt, "exposedAt");
    }
}
