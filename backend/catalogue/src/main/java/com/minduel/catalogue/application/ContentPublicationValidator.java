package com.minduel.catalogue.application;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Fail-closed provenance and rights validation before any content becomes ACTIVE. */
public final class ContentPublicationValidator {
    private static final Set<String> OWNERSHIP = Set.of("OWNED", "LICENSED", "PUBLIC_DOMAIN");
    private static final Set<String> COMMERCIAL_USE = Set.of("APPROVED", "NOT_APPLICABLE");

    private ContentPublicationValidator() {}

    public static void requirePublishable(Evidence evidence) {
        Objects.requireNonNull(evidence, "evidence");
        requireText(evidence.sourceRef(), "sourceRef");
        requireText(evidence.licenceRef(), "licenceRef");
        Objects.requireNonNull(evidence.reviewerId(), "reviewerId");
        if (evidence.reviewerId().equals(evidence.authorId())) {
            throw new IllegalArgumentException("reviewer must differ from author");
        }
        if (!OWNERSHIP.contains(normalise(evidence.ownershipStatus()))) {
            throw new IllegalArgumentException("ownershipStatus is not approved");
        }
        if (!COMMERCIAL_USE.contains(normalise(evidence.commercialUseStatus()))) {
            throw new IllegalArgumentException("commercialUseStatus is not approved");
        }
    }

    private static String normalise(String value) {
        return Objects.requireNonNull(value, "status").strip().toUpperCase(Locale.ROOT);
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank() || value.length() > 255) {
            throw new IllegalArgumentException(field + " is required");
        }
    }

    public record Evidence(
            String sourceRef,
            String licenceRef,
            String ownershipStatus,
            String commercialUseStatus,
            UUID authorId,
            UUID reviewerId) {
        public Evidence {
            Objects.requireNonNull(authorId, "authorId");
        }
    }
}
