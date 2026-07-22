package com.minduel.catalogue.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Internal weighted competition-question association; never return this entity from an API. */
@Entity
@Immutable
@IdClass(CompetitionQuestionId.class)
@Table(name = "competition_question", schema = "minduel")
public class CompetitionQuestionEntity {
    @Id
    @Column(name = "competition_version_id", nullable = false, updatable = false)
    private UUID competitionVersionId;

    @Id
    @Column(name = "question_version_id", nullable = false, updatable = false)
    private UUID questionVersionId;

    @Column(name = "weight", nullable = false, updatable = false, precision = 6, scale = 5)
    private BigDecimal weight;

    protected CompetitionQuestionEntity() {}

    public CompetitionQuestionEntity(
            UUID competitionVersionId, UUID questionVersionId, BigDecimal weight) {
        this.competitionVersionId = Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        this.questionVersionId = Objects.requireNonNull(questionVersionId, "questionVersionId");
        this.weight = Objects.requireNonNull(weight, "weight");
    }

    public UUID getCompetitionVersionId() {
        return competitionVersionId;
    }

    public UUID getQuestionVersionId() {
        return questionVersionId;
    }

    public BigDecimal getWeight() {
        return weight;
    }
}
