package com.minduel.consent.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Append-only consent evidence. Database triggers reject updates and deletes. */
@Entity
@Table(name = "consent_record", schema = "minduel")
public class ConsentRecordEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "consent_type", nullable = false, updatable = false, length = 40)
    private String consentType;

    @Column(name = "policy_document_id", updatable = false)
    private UUID policyDocumentId;

    @Column(name = "decision", nullable = false, updatable = false, length = 20)
    private String decision;

    @Column(name = "language", nullable = false, updatable = false, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "source", nullable = false, updatable = false, length = 30)
    private String source;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String evidenceJson;

    protected ConsentRecordEntity() {}

    public ConsentRecordEntity(
            UUID id,
            UUID accountId,
            String consentType,
            UUID policyDocumentId,
            String decision,
            String language,
            Instant recordedAt,
            String source,
            String evidenceJson) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.consentType = requireNonBlank(consentType, "consentType");
        this.policyDocumentId = policyDocumentId;
        this.decision = requireDecision(decision);
        this.language = requireLanguage(language);
        this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt");
        this.source = requireNonBlank(source, "source");
        this.evidenceJson = requireNonBlank(evidenceJson, "evidenceJson");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getConsentType() {
        return consentType;
    }

    public UUID getPolicyDocumentId() {
        return policyDocumentId;
    }

    public String getDecision() {
        return decision;
    }

    public String getLanguage() {
        return language;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public String getSource() {
        return source;
    }

    public String getEvidenceJson() {
        return evidenceJson;
    }

    private static String requireDecision(String value) {
        if (!"ACCEPT".equals(value) && !"WITHDRAW".equals(value)) {
            throw new IllegalArgumentException("decision must be ACCEPT or WITHDRAW");
        }
        return value;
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
}
