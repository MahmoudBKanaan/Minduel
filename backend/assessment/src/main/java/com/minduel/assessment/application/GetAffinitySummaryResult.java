package com.minduel.assessment.application;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record GetAffinitySummaryResult(
        UUID vectorVersionId,
        List<SummarySection> summarySections,
        ConfidenceBand confidenceBand,
        String qualityNotice,
        boolean matchingUse,
        OffsetDateTime retakeAllowedAt) {
    public GetAffinitySummaryResult {
        summarySections = List.copyOf(summarySections);
    }

    public record SummarySection(String id, String title, String body) {}

    public enum ConfidenceBand {
        LOW,
        MEDIUM,
        HIGH
    }
}
