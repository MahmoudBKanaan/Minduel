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

/** Internal governed competition version; API contracts remain separate. */
@Entity
@Table(name = "competition_version", schema = "minduel")
public class CompetitionVersionEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "competition_id", nullable = false, updatable = false)
    private UUID competitionId;

    @Column(name = "version", nullable = false, updatable = false)
    private int version;

    @Column(name = "language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Column(name = "lifecycle", nullable = false, length = 20)
    private String lifecycle;

    @Column(name = "difficulty", nullable = false, updatable = false, length = 20)
    private String difficulty;

    @Column(name = "duration_minutes", nullable = false, updatable = false)
    private int durationMinutes;

    @Column(name = "safety_class", nullable = false, updatable = false, length = 30)
    private String safetyClass;

    @Column(name = "content_hash", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String contentHash;

    @Column(name = "author_id", nullable = false, updatable = false)
    private UUID authorId;

    @Column(name = "approver_id")
    private UUID approverId;

    @Column(name = "activated_at")
    private Instant activatedAt;

    protected CompetitionVersionEntity() {}

    public CompetitionVersionEntity(
            UUID id,
            UUID competitionId,
            int version,
            String language,
            String lifecycle,
            String difficulty,
            int durationMinutes,
            String safetyClass,
            String contentHash,
            UUID authorId,
            UUID approverId,
            Instant activatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.competitionId = Objects.requireNonNull(competitionId, "competitionId");
        this.version = version;
        this.language = Objects.requireNonNull(language, "language");
        this.lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
        this.difficulty = Objects.requireNonNull(difficulty, "difficulty");
        this.durationMinutes = durationMinutes;
        this.safetyClass = Objects.requireNonNull(safetyClass, "safetyClass");
        this.contentHash = Objects.requireNonNull(contentHash, "contentHash");
        this.authorId = Objects.requireNonNull(authorId, "authorId");
        this.approverId = approverId;
        this.activatedAt = activatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCompetitionId() {
        return competitionId;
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

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public String getSafetyClass() {
        return safetyClass;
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
