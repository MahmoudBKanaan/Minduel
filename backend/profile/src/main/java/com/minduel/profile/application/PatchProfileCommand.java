package com.minduel.profile.application;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public record PatchProfileCommand(
        String alias,
        UUID avatarId,
        String bio,
        String countryBand,
        String educationBand,
        List<String> interests,
        Visibility visibility,
        MatchingUse matchingUse,
        List<GetProfileResult.ContentBoundary> contentBoundaries,
        String idempotencyKey) {
    public PatchProfileCommand {
        interests = interests == null ? null : List.copyOf(interests);
        contentBoundaries = contentBoundaries == null ? null : List.copyOf(contentBoundaries);
        if (alias != null && (!alias.matches("^[\\p{L}\\p{N}_-]{3,30}$"))) {
            throw new IllegalArgumentException("alias is invalid");
        }
        if (bio != null && bio.length() > 500) {
            throw new IllegalArgumentException("bio is invalid");
        }
        if (countryBand != null && countryBand.length() > 64) {
            throw new IllegalArgumentException("countryBand is invalid");
        }
        if (educationBand != null && educationBand.length() > 100) {
            throw new IllegalArgumentException("educationBand is invalid");
        }
        if (interests != null
                && (interests.size() > 20
                        || new HashSet<>(interests).size() != interests.size()
                        || interests.stream()
                                .anyMatch(value -> value == null || value.isBlank() || value.length() > 50))) {
            throw new IllegalArgumentException("interests are invalid");
        }
        if (contentBoundaries != null
                && (contentBoundaries.size() > 16
                        || new HashSet<>(contentBoundaries).size() != contentBoundaries.size())) {
            throw new IllegalArgumentException("contentBoundaries are invalid");
        }
        if (alias == null
                && avatarId == null
                && bio == null
                && countryBand == null
                && educationBand == null
                && interests == null
                && visibility == null
                && matchingUse == null
                && contentBoundaries == null) {
            throw new IllegalArgumentException("At least one explicit profile field is required");
        }
        if (idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128
                || !idempotencyKey.matches("^[A-Za-z0-9._~-]+$")) {
            throw new IllegalArgumentException("idempotencyKey is invalid");
        }
    }

    public record Visibility(Boolean countryBand, Boolean educationBand, Boolean interests, Boolean bio) {}

    public record MatchingUse(Boolean affinityVector, Boolean interests) {}
}
