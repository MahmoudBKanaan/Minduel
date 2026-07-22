package com.minduel.profile.api.model;

import jakarta.annotation.Generated;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetProfileResponse(
        String alias,
        UUID avatarId,
        OptionalFields optionalFields,
        VisibilitySettings visibilitySettings,
        MatchingSettings matchingSettings,
        Language language,
        List<ContentBoundary> contentBoundaries) {
    public GetProfileResponse {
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
