package com.minduel.consent.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Localised policy persistence model; map to API policy contracts before returning content. */
@Entity
@Table(name = "policy_localisation", schema = "minduel")
public class PolicyLocalisationEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "policy_document_id", nullable = false, updatable = false)
    private UUID policyDocumentId;

    @Column(name = "language", nullable = false, updatable = false, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "body", nullable = false, columnDefinition = "text")
    private String body;

    @Column(name = "body_hash", nullable = false, columnDefinition = "char(64)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String bodyHash;

    protected PolicyLocalisationEntity() {}

    public PolicyLocalisationEntity(
            UUID id, UUID policyDocumentId, String language, String title, String body, String bodyHash) {
        this.id = Objects.requireNonNull(id, "id");
        this.policyDocumentId = Objects.requireNonNull(policyDocumentId, "policyDocumentId");
        this.language = requireLanguage(language);
        this.title = requireNonBlank(title, "title");
        this.body = requireNonBlank(body, "body");
        this.bodyHash = requireSha256(bodyHash);
    }

    public UUID getId() {
        return id;
    }

    public UUID getPolicyDocumentId() {
        return policyDocumentId;
    }

    public String getLanguage() {
        return language;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getBodyHash() {
        return bodyHash;
    }

    private static String requireLanguage(String value) {
        if (!"en".equals(value) && !"ar".equals(value)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        return value;
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name);
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return required;
    }

    private static String requireSha256(String value) {
        String required = Objects.requireNonNull(value, "bodyHash");
        if (!required.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("bodyHash must be a lowercase SHA-256 value");
        }
        return required;
    }
}
