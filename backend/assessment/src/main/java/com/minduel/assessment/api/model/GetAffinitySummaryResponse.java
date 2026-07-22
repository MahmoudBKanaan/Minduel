package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetAffinitySummaryResponse(
        UUID vectorVersionId,
        List<SummarySection> summarySections,
        ConfidenceBand confidenceBand,
        String qualityNotice,
        boolean matchingUse,
        OffsetDateTime retakeAllowedAt) {
    public GetAffinitySummaryResponse {
        summarySections = List.copyOf(summarySections);
    }

    public record SummarySection(String id, String title, String body) {}

    public enum ConfidenceBand {
        LOW,
        MEDIUM,
        HIGH
    }
}
