package com.minduel.catalogue.infrastructure.importer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;

/**
 * Controlled catalogue import document (JSON). Competitions and questions are imported as DRAFT only.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record CatalogueImportDocument(
        String schemaVersion,
        String catalogueVersionLabel,
        String licenceRef,
        String authorId,
        String reviewerId,
        List<CompetitionRow> competitions,
        List<QuestionRow> questions) {

    @JsonIgnoreProperties(ignoreUnknown = true)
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
            String contentHash) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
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
            String contentHash) {}
}
