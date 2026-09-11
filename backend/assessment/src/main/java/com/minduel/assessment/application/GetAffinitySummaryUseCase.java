package com.minduel.assessment.application;

import java.util.HashSet;

/**
 * Retrieves a localized, participant-owned, non-diagnostic broad summary. This read requires no
 * idempotency key and must never expose vector dimensions, values or another participant's data.
 */
public interface GetAffinitySummaryUseCase {
    default GetAffinitySummaryResult get(GetAffinitySummaryQuery query, ActorContext actorContext) {
        if (query == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Affinity query and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        GetAffinitySummaryResult result = getOwnedVersionSummary(query, actorContext);
        if (result == null
                || result.vectorVersionId() == null
                || result.confidenceBand() == null
                || result.qualityNotice() == null
                || result.qualityNotice().isBlank()
                || result.qualityNotice().length() > 1000
                || result.summarySections().isEmpty()
                || result.summarySections().size() > 32
                || result.summarySections().stream()
                        .anyMatch(section -> section == null
                                || section.id() == null
                                || !section.id().matches("^[A-Z][A-Z0-9_]{2,63}$")
                                || section.title() == null
                                || section.title().isBlank()
                                || section.body() == null
                                || section.body().isBlank())
                || new HashSet<>(result.summarySections().stream()
                                        .map(GetAffinitySummaryResult.SummarySection::id)
                                        .toList())
                                .size()
                        != result.summarySections().size()) {
            throw new StateConflictException();
        }
        return result;
    }

    GetAffinitySummaryResult getOwnedVersionSummary(GetAffinitySummaryQuery query, ActorContext actorContext);
}
