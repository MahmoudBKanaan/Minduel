package com.minduel.analytics.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Minimised analytics event with redacted, bounded payload. */
public record AnalyticsEvent(
        UUID id,
        UUID accountPseudonym,
        String eventName,
        int schemaVersion,
        Map<String, Object> payloadJson,
        String consentClass,
        Instant occurredAt) {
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
            "notes");

    public AnalyticsEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(eventName, "eventName");
        Objects.requireNonNull(consentClass, "consentClass");
        Objects.requireNonNull(occurredAt, "occurredAt");
        payloadJson = Map.copyOf(Objects.requireNonNull(payloadJson, "payloadJson"));
        if (eventName.isBlank() || eventName.length() > 100) {
            throw new IllegalArgumentException("eventName must contain 1..100 characters");
        }
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be at least 1");
        }
        if (!CONSENT_CLASSES.contains(consentClass)) {
            throw new IllegalArgumentException("unsupported consent class");
        }
        scanKeys(payloadJson);
    }

    @Override
    public Map<String, Object> payloadJson() {
        return new LinkedHashMap<>(payloadJson);
    }

    private static void scanKeys(Object node) {
        if (node instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey())
                        .toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9]", "");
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
}
