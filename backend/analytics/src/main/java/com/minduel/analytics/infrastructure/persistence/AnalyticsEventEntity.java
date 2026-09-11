package com.minduel.analytics.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * Internal minimised analytics event with redacted, bounded payload; never return this entity from
 * an API.
 */
@Entity
@Table(name = "analytics_event", schema = "minduel")
public class AnalyticsEventEntity implements Persistable<UUID> {
    private static final Set<String> CONSENT_CLASSES = Set.of("ESSENTIAL", "OPTIONAL", "EXPERIMENT");
    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "vector",
            "affinityvector",
            "rawvector",
            "vectorvalues",
            "answer",
            "answers",
            "rawanswer",
            "rawanswers",
            "assessmentanswer",
            "reportnote",
            "reportnotes",
            "note",
            "notes",
            "email",
            "phonenumber",
            "accesstoken",
            "refreshtoken",
            "privateidentity",
            "privatidentity",
            "birthdate",
            "dateofbirth",
            "audio",
            "recording",
            "token",
            "password",
            "secret",
            "striketotal");
    private static final int MAX_PAYLOAD_BYTES = 8192;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_pseudonym", updatable = false)
    private UUID accountPseudonym;

    @Column(name = "event_name", nullable = false, updatable = false, length = 100)
    private String eventName;

    @Column(name = "schema_version", nullable = false, updatable = false)
    private int schemaVersion;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private Map<String, Object> payloadJson;

    @Column(name = "consent_class", nullable = false, updatable = false, length = 20)
    private String consentClass;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected AnalyticsEventEntity() {}

    public AnalyticsEventEntity(
            UUID id,
            UUID accountPseudonym,
            String eventName,
            int schemaVersion,
            Map<String, Object> payloadJson,
            String consentClass,
            Instant occurredAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountPseudonym = accountPseudonym;
        this.eventName = Objects.requireNonNull(eventName, "eventName");
        this.schemaVersion = schemaVersion;
        this.payloadJson = Map.copyOf(Objects.requireNonNull(payloadJson, "payloadJson"));
        this.consentClass = Objects.requireNonNull(consentClass, "consentClass");
        this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
        if (eventName.isBlank() || eventName.length() > 100) {
            throw new IllegalArgumentException("eventName must contain 1..100 characters");
        }
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be at least 1");
        }
        if (!CONSENT_CLASSES.contains(consentClass)) {
            throw new IllegalArgumentException("unsupported consent class");
        }
        requireRedactedAndBounded(this.payloadJson);
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return true;
    }

    public UUID getAccountPseudonym() {
        return accountPseudonym;
    }

    public String getEventName() {
        return eventName;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public Map<String, Object> getPayloadJson() {
        return new LinkedHashMap<>(payloadJson);
    }

    public String getConsentClass() {
        return consentClass;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    private static void requireRedactedAndBounded(Map<String, Object> payload) {
        scanKeys(payload);
        int approximateBytes = approximateUtf8Bytes(payload);
        if (approximateBytes > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("payload_json exceeds 8 KiB bound");
        }
    }

    private static void scanKeys(Object node) {
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key =
                        String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                if (PROHIBITED_KEYS.contains(key)) {
                    throw new IllegalArgumentException(
                            "payload_json must not contain raw vectors, answers or report notes");
                }
                scanKeys(entry.getValue());
            }
        } else if (node instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                scanKeys(item);
            }
        }
    }

    private static int approximateUtf8Bytes(Object node) {
        if (node == null) {
            return 4;
        }
        if (node instanceof String text) {
            return text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length + 2;
        }
        if (node instanceof Number || node instanceof Boolean) {
            return node.toString().length();
        }
        if (node instanceof Map<?, ?> map) {
            int total = 2;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                total += approximateUtf8Bytes(String.valueOf(entry.getKey()));
                total += approximateUtf8Bytes(entry.getValue());
                total += 2;
            }
            return total;
        }
        if (node instanceof Iterable<?> iterable) {
            int total = 2;
            for (Object item : iterable) {
                total += approximateUtf8Bytes(item) + 1;
            }
            return total;
        }
        return String.valueOf(node).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
    }
}
