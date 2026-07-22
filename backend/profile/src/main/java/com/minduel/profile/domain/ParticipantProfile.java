package com.minduel.profile.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record ParticipantProfile(
        UUID accountId,
        String alias,
        String aliasCanonical,
        UUID avatarId,
        Optional<String> bio,
        Optional<String> countryBand,
        Optional<String> educationBand,
        String language,
        long version,
        Instant createdAt,
        Instant updatedAt) {
    public ParticipantProfile {
        Objects.requireNonNull(accountId, "accountId");
        alias = ProfileTextRules.normalizeAlias(alias);
        String expectedCanonical = ProfileTextRules.canonicalAlias(alias);
        if (!expectedCanonical.equals(aliasCanonical)) {
            throw new IllegalArgumentException("aliasCanonical must be derived from the normalized alias");
        }
        Objects.requireNonNull(avatarId, "avatarId");
        bio = Objects.requireNonNull(bio, "bio").map(ProfileTextRules::normalizeBio);
        countryBand = Objects.requireNonNull(countryBand, "countryBand");
        educationBand = Objects.requireNonNull(educationBand, "educationBand");
        if (!"en".equals(language) && !"ar".equals(language)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }
}
