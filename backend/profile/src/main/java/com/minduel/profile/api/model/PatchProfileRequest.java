package com.minduel.profile.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record PatchProfileRequest(
        @Size(min = 3, max = 30) @Pattern(regexp = "^[\\p{L}\\p{N}_-]+$") String alias,

        UUID avatarId,
        @Size(max = 500) String bio,
        @Size(max = 64) String countryBand,
        @Size(max = 100) String educationBand,
        @Size(max = 20) List<@Size(min = 1, max = 50) String> interests,
        @Valid Visibility visibility,
        @Valid MatchingUse matchingUse,
        @Size(max = 16) List<ContentBoundary> contentBoundaries) {
    public PatchProfileRequest {
        interests = interests == null ? null : List.copyOf(interests);
        contentBoundaries = contentBoundaries == null ? null : List.copyOf(contentBoundaries);
    }

    public record Visibility(Boolean countryBand, Boolean educationBand, Boolean interests, Boolean bio) {}

    public record MatchingUse(Boolean affinityVector, Boolean interests) {}

    public enum ContentBoundary {
        POLITICS,
        RELIGION,
        RELATIONSHIPS,
        SEXUAL_CONTENT,
        SUBSTANCE_USE,
        GAMBLING
    }
}
