package com.minduel.catalogue.infrastructure.importer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Controlled catalogue import document (JSON). Competitions and questions are imported as DRAFT only.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CatalogueImportDocument(
        String schemaVersion,
        String catalogueVersionLabel,
        String licenceRef,
        String authorId,
        String reviewerId,
        List<CompetitionRow> competitions,
        List<QuestionRow> questions) {
    public CatalogueImportDocument {
        competitions = competitions == null ? null : List.copyOf(competitions);
        questions = questions == null ? null : List.copyOf(questions);
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record CompetitionRow(
            String stableKey,
            String language,
            String difficulty,
            int durationMinutes,
            String safetyClass,
            String title,
            String description,
            List<String> examples,
            List<String> warnings,
            List<Double> affinityVector,
            String contentHash) {
        public CompetitionRow {
            examples = examples == null ? null : List.copyOf(examples);
            warnings = warnings == null ? null : List.copyOf(warnings);
            affinityVector = affinityVector == null ? null : List.copyOf(affinityVector);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record QuestionRow(
            String stableKey,
            String language,
            String wording,
            String scoringGuidance,
            List<String> tags,
            String difficulty,
            String safetyClass,
            String sourceRef,
            String licenceRef,
            List<Double> affinityTarget,
            Boolean neutralAffinityTarget,
            String contentHash) {
        public QuestionRow {
            tags = tags == null ? null : List.copyOf(tags);
            affinityTarget = affinityTarget == null ? null : List.copyOf(affinityTarget);
        }
    }
}
