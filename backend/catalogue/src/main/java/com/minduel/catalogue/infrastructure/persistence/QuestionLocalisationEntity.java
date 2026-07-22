package com.minduel.catalogue.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal localised question content; never return this persistence entity from an API. */
@Entity
@Immutable
@Table(name = "question_localisation", schema = "minduel")
public class QuestionLocalisationEntity {
    @Id
    @Column(name = "question_version_id", nullable = false, updatable = false)
    private UUID questionVersionId;

    @Column(name = "wording", nullable = false, updatable = false, columnDefinition = "text")
    private String wording;

    @Column(name = "explanation", updatable = false, columnDefinition = "text")
    private String explanation;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags", nullable = false, updatable = false, columnDefinition = "jsonb")
    private List<String> tags;

    protected QuestionLocalisationEntity() {}

    public QuestionLocalisationEntity(
            UUID questionVersionId, String wording, String explanation, List<String> tags) {
        this.questionVersionId = Objects.requireNonNull(questionVersionId, "questionVersionId");
        this.wording = Objects.requireNonNull(wording, "wording");
        this.explanation = explanation;
        this.tags = List.copyOf(Objects.requireNonNull(tags, "tags"));
    }

    public UUID getQuestionVersionId() {
        return questionVersionId;
    }

    public String getWording() {
        return wording;
    }

    public String getExplanation() {
        return explanation;
    }

    public List<String> getTags() {
        return List.copyOf(tags);
    }
}
