package com.minduel.assessment.infrastructure.importer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Map;

/**
 * Controlled assessment content pack JSON model (schema versioned). Not a public API DTO.
 *
 * <p>Candidate packs (ACP-1) are imported only as {@code DRAFT}/{@code PILOT} — never as
 * production-approved content.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AssessmentPackDocument(
        String schemaVersion,
        String assessmentId,
        String semanticVersion,
        String algorithmVersion,
        String lifecycle,
        Boolean productionApproved,
        String contentHash,
        String authorId,
        String reviewerId,
        Approval approval,
        List<Item> items,
        List<ConsistencyPair> consistencyPairs) {

    public AssessmentPackDocument {
        items = items == null ? null : List.copyOf(items);
        consistencyPairs = consistencyPairs == null ? null : List.copyOf(consistencyPairs);
    }

    /** Convenience factory for unit tests without approval metadata. */
    public static AssessmentPackDocument of(
            String schemaVersion,
            String semanticVersion,
            String algorithmVersion,
            String contentHash,
            String authorId,
            String reviewerId,
            List<Item> items,
            List<ConsistencyPair> consistencyPairs) {
        return new AssessmentPackDocument(
                schemaVersion,
                "ACP-1",
                semanticVersion,
                algorithmVersion,
                "DRAFT",
                false,
                contentHash,
                authorId,
                reviewerId,
                null,
                items,
                consistencyPairs);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(
            String stableKey,
            int ordinal,
            boolean reverseKey,
            double itemQuality,
            List<Double> weights,
            Map<String, Localisation> localisations) {
        public Item {
            weights = weights == null ? null : List.copyOf(weights);
            localisations = localisations == null ? null : Map.copyOf(localisations);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Localisation(String wording, String optionA, String optionB, String wordingHash) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ConsistencyPair(String firstStableKey, String secondStableKey, String relation, double weight) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Approval(String status, String approvedBy, String approvedAt, String notes) {}
}
