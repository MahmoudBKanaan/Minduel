package com.minduel.catalogue.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Internal exposure history; never return this persistence entity from an API. */
@Entity
@Immutable
@Table(name = "question_exposure", schema = "minduel")
public class QuestionExposureEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "question_version_id", nullable = false, updatable = false)
    private UUID questionVersionId;

    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Column(name = "exposed_at", nullable = false, updatable = false)
    private Instant exposedAt;

    protected QuestionExposureEntity() {}

    public QuestionExposureEntity(
            UUID id, UUID accountId, UUID questionVersionId, UUID battleId, Instant exposedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.questionVersionId = Objects.requireNonNull(questionVersionId, "questionVersionId");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.exposedAt = Objects.requireNonNull(exposedAt, "exposedAt");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getQuestionVersionId() {
        return questionVersionId;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public Instant getExposedAt() {
        return exposedAt;
    }
}
