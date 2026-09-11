package com.minduel.assessment.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal localised assessment content; API contracts remain separate. */
@Entity
@Immutable
@Table(name = "assessment_item_localisation", schema = "minduel")
public class AssessmentItemLocalisationEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "assessment_item_id", nullable = false, updatable = false)
    private UUID assessmentItemId;

    @Column(name = "language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Column(name = "wording", nullable = false, updatable = false, columnDefinition = "text")
    private String wording;

    @Column(name = "option_a", nullable = false, updatable = false, columnDefinition = "text")
    private String optionA;

    @Column(name = "option_b", nullable = false, updatable = false, columnDefinition = "text")
    private String optionB;

    @Column(name = "wording_hash", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String wordingHash;

    @Column(name = "reviewed_by", updatable = false)
    private UUID reviewedBy;

    protected AssessmentItemLocalisationEntity() {}

    public AssessmentItemLocalisationEntity(
            UUID id,
            UUID assessmentItemId,
            String language,
            String wording,
            String optionA,
            String optionB,
            String wordingHash,
            UUID reviewedBy) {
        this.id = Objects.requireNonNull(id, "id");
        this.assessmentItemId = Objects.requireNonNull(assessmentItemId, "assessmentItemId");
        this.language = Objects.requireNonNull(language, "language");
        this.wording = Objects.requireNonNull(wording, "wording");
        this.optionA = Objects.requireNonNull(optionA, "optionA");
        this.optionB = Objects.requireNonNull(optionB, "optionB");
        this.wordingHash = Objects.requireNonNull(wordingHash, "wordingHash");
        this.reviewedBy = reviewedBy;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAssessmentItemId() {
        return assessmentItemId;
    }

    public String getLanguage() {
        return language;
    }

    public String getWording() {
        return wording;
    }

    public String getOptionA() {
        return optionA;
    }

    public String getOptionB() {
        return optionB;
    }

    public String getWordingHash() {
        return wordingHash;
    }

    public UUID getReviewedBy() {
        return reviewedBy;
    }
}
