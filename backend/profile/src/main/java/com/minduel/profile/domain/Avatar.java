package com.minduel.profile.domain;

import java.util.Objects;
import java.util.UUID;

public record Avatar(
        UUID id,
        int version,
        String assetKey,
        String altEn,
        String altAr,
        String lifecycle,
        String licenceRef,
        String contentHash) {
    public Avatar {
        Objects.requireNonNull(id, "id");
        if (version <= 0) {
            throw new IllegalArgumentException("version must be positive");
        }
        assetKey = requireNonBlank(assetKey, "assetKey");
        altEn = requireNonBlank(altEn, "altEn");
        altAr = requireNonBlank(altAr, "altAr");
        if (!"DRAFT".equals(lifecycle) && !"ACTIVE".equals(lifecycle) && !"RETIRED".equals(lifecycle)) {
            throw new IllegalArgumentException("unsupported avatar lifecycle");
        }
        licenceRef = requireNonBlank(licenceRef, "licenceRef");
        contentHash = Objects.requireNonNull(contentHash, "contentHash");
        if (!contentHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("contentHash must be a lowercase SHA-256 value");
        }
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }
}
