package com.minduel.consent.application;

import java.time.OffsetDateTime;
import java.util.List;

public record ListPoliciesResult(List<Policy> policies) {
    public ListPoliciesResult {
        policies = List.copyOf(policies);
    }

    public record Policy(
            Type type,
            String version,
            String title,
            String body,
            boolean mandatory,
            OffsetDateTime publishedAt,
            String hash) {}

    /** Application projection of {@link com.minduel.consent.domain.PolicyType}. */
    public enum Type {
        TERMS,
        PRIVACY,
        COMMUNITY_RULES,
        PROFILING,
        MATCHING_USE,
        OPTIONAL_ANALYTICS,
        MARKETING
    }
}
