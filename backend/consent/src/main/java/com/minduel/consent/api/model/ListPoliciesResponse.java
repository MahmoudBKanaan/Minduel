package com.minduel.consent.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.List;

@Generated("minduel-openapi-contract")
public record ListPoliciesResponse(List<Policy> policies) {
    public ListPoliciesResponse {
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
