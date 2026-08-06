package com.minduel.catalogue.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal governed question version; never return this persistence entity from an API. */
@Entity
@Table(name = "question_version", schema = "minduel")
public class QuestionVersionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "question_id", nullable = false, updatable = false)
    private UUID questionId;

    @Column(name = "version", nullable = false, updatable = false)
    private int version;

    @Column(name = "language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Column(name = "lifecycle", nullable = false, length = 20)
    private String lifecycle;

    @Column(name = "difficulty", nullable = false, updatable = false, length = 20)
    private String difficulty;

    @Column(name = "safety_class", nullable = false, updatable = false, length = 30)
    private String safetyClass;

    @Column(name = "scoring_guidance", nullable = false, updatable = false, columnDefinition = "text")
    private String scoringGuidance;

    @Column(name = "source_ref", nullable = false, updatable = false, length = 255)
    private String sourceRef;

    @Column(name = "licence_ref", nullable = false, updatable = false, length = 255)
    private String licenceRef;

    @Column(name = "content_hash", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String contentHash;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "approver_id")
    private UUID approverId;

    @Column(name = "activated_at")
    private Instant activatedAt;

    protected QuestionVersionEntity() {}

    public QuestionVersionEntity(
            UUID id,
            UUID questionId,
            int version,
            String language,
            String lifecycle,
            String difficulty,
            String safetyClass,
            String scoringGuidance,
            String sourceRef,
            String licenceRef,
            String contentHash,
            UUID authorId,
            UUID approverId,
            Instant activatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.questionId = Objects.requireNonNull(questionId, "questionId");
        this.version = version;
        this.language = Objects.requireNonNull(language, "language");
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
        this.difficulty = Objects.requireNonNull(difficulty, "difficulty");
        this.safetyClass = Objects.requireNonNull(safetyClass, "safetyClass");
        this.scoringGuidance = Objects.requireNonNull(scoringGuidance, "scoringGuidance");
        this.sourceRef = Objects.requireNonNull(sourceRef, "sourceRef");
        this.licenceRef = Objects.requireNonNull(licenceRef, "licenceRef");
        this.contentHash = Objects.requireNonNull(contentHash, "contentHash");
        this.authorId = Objects.requireNonNull(authorId, "authorId");
        this.approverId = approverId;
        this.activatedAt = activatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getQuestionId() {
        return questionId;
    }

    public int getVersion() {
        return version;
    }

    public String getLanguage() {
        return language;
    }

    public String getLifecycle() {
        return lifecycle;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public String getSafetyClass() {
        return safetyClass;
    }

    public String getScoringGuidance() {
        return scoringGuidance;
    }

    public String getSourceRef() {
        return sourceRef;
    }

    public String getLicenceRef() {
        return licenceRef;
    }

    public String getContentHash() {
        return contentHash;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public UUID getApproverId() {
        return approverId;
    }

    public Instant getActivatedAt() {
        return activatedAt;
    }
}
