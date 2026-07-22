package com.minduel.profile.application;

import java.util.List;
import java.util.UUID;

public record GetProfileResult(
        String alias,
        UUID avatarId,
        OptionalFields optionalFields,
        VisibilitySettings visibilitySettings,
        MatchingSettings matchingSettings,
        Language language,
        List<ContentBoundary> contentBoundaries) {
    public GetProfileResult {
        contentBoundaries = List.copyOf(contentBoundaries);
    }

    public record OptionalFields(
            String countryBand, String education, List<String> interests, String selfDescription) {
        public OptionalFields {
            interests = List.copyOf(interests);
        }
    }

    public record VisibilitySettings(
            boolean countryBand, boolean education, boolean interests, boolean selfDescription) {}

    public record MatchingSettings(boolean affinityVector, boolean interests) {}

    public enum Language {
        en,
        ar
    }

    public enum ContentBoundary {
        POLITICS,
        RELIGION,
        RELATIONSHIPS,
        SEXUAL_CONTENT,
        SUBSTANCE_USE,
        GAMBLING
    }
}
