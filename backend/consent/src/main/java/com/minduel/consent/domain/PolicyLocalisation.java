package com.minduel.consent.domain;

import java.util.Objects;
import java.util.UUID;

public record PolicyLocalisation(
        UUID id,
        UUID policyDocumentId,
        String language,
        String title,
        String body,
        String bodyHash) {
    public PolicyLocalisation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(policyDocumentId, "policyDocumentId");
        if (!"en".equals(language) && !"ar".equals(language)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        title = requireNonBlank(title, "title");
        body = requireNonBlank(body, "body");
        bodyHash = Objects.requireNonNull(bodyHash, "bodyHash");
        if (!bodyHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("bodyHash must be a lowercase SHA-256 value");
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
