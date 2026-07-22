package com.minduel.profile.api.model;

import jakarta.annotation.Generated;
import java.util.List;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record PatchProfileResponse(
        String alias,
        UUID avatarId,
        GetProfileResponse.OptionalFields optionalFields,
        GetProfileResponse.VisibilitySettings visibilitySettings,
        GetProfileResponse.MatchingSettings matchingSettings,
        GetProfileResponse.Language language,
        List<GetProfileResponse.ContentBoundary> contentBoundaries,
        long version) {
    public PatchProfileResponse {
        contentBoundaries = List.copyOf(contentBoundaries);
    }
}
