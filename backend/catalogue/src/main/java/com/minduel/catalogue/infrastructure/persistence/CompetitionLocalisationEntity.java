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

/** Internal localised competition content; API contracts remain separate. */
@Entity
@Immutable
@Table(name = "competition_localisation", schema = "minduel")
public class CompetitionLocalisationEntity {
    @Id
    @Column(name = "competition_version_id", nullable = false, updatable = false)
    private UUID competitionVersionId;

    @Column(name = "title", nullable = false, updatable = false, length = 200)
    private String title;

    @Column(name = "description", nullable = false, updatable = false, columnDefinition = "text")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "examples", nullable = false, updatable = false, columnDefinition = "jsonb")
    private List<String> examples;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "warnings", nullable = false, updatable = false, columnDefinition = "jsonb")
    private List<String> warnings;

    @Column(
            name = "search_document",
            insertable = false,
            updatable = false,
            columnDefinition = "tsvector")
    private String searchDocument;

    protected CompetitionLocalisationEntity() {}

    public CompetitionLocalisationEntity(
            UUID competitionVersionId,
            String title,
            String description,
            List<String> examples,
            List<String> warnings) {
        this.competitionVersionId = Objects.requireNonNull(competitionVersionId, "competitionVersionId");
        this.title = Objects.requireNonNull(title, "title");
        this.description = Objects.requireNonNull(description, "description");
        this.examples = List.copyOf(examples);
        this.warnings = List.copyOf(warnings);
    }

    public UUID getCompetitionVersionId() {
        return competitionVersionId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public List<String> getExamples() {
        return List.copyOf(examples);
    }

    public List<String> getWarnings() {
        return List.copyOf(warnings);
    }

    public String getSearchDocument() {
        return searchDocument;
    }
}
