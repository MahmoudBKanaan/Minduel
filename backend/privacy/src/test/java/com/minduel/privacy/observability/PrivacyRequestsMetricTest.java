package com.minduel.privacy.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.privacy.domain.PrivacyRequest;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2089: emit representative {@code privacy.requests} events and assert the allowed label set
 * and absence of prohibited values (KB NFR-016 / NFR-037).
 */
class PrivacyRequestsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId", "alias", "vector", "affinity_vector", "report_note", "token", "exportObjectKey", "object_key");

    private SimpleMeterRegistry registry;
    private PrivacyRequestsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new PrivacyRequestsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("privacy.requests", PrivacyRequestsMetrics.METRIC_NAME);
        assertEquals(Set.of("type", "status", "age_bucket"), PrivacyRequestsMetrics.ALLOWED_LABELS);
        assertFalse(PrivacyRequestsMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        Instant t0 = Instant.parse("2026-07-01T00:00:00Z");
        service.record("EXPORT", "REQUESTED", Duration.ofMinutes(30));
        service.record("EXPORT", "PROCESSING", Duration.ofHours(6));
        service.record("EXPORT", "READY", Duration.ofDays(2));
        service.record("DELETION", "RESTRICTED", Duration.ofDays(10));
        service.record("DELETION", "COMPLETED", Duration.ofDays(40));
        service.record("DELETION", "FAILED", Duration.ofHours(2));

        PrivacyRequest request = new PrivacyRequest(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "EXPORT",
                "PROCESSING",
                t0,
                t0.plus(Duration.ofDays(30)),
                null,
                null,
                null,
                List.of(),
                0L);
        service.record(request, t0.plus(Duration.ofHours(3)));

        service.record("token=abc", "alias=Shadow", "report_note=x");
        service.record(
                "account_id=550e8400-e29b-41d4-a716-446655440000", "export_object_key=s3://bucket/secret", "999999");
        service.record("EXPORT", "COMPLETED", "1_24h");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(PrivacyRequestsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(PrivacyRequestsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(PrivacyRequestsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("export_object"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("object_key"), tag.toString());
            }
        }
    }

    @Test
    void typeStatusAndAgeAreAllowListed() {
        assertEquals("EXPORT", PrivacyRequestsMetrics.type("export"));
        assertEquals("DELETION", PrivacyRequestsMetrics.type("DELETION"));
        assertEquals("unknown", PrivacyRequestsMetrics.type("token=x"));
        assertEquals("REQUESTED", PrivacyRequestsMetrics.status("requested"));
        assertEquals("unknown", PrivacyRequestsMetrics.status("report_note=x"));
        assertEquals("0_1h", PrivacyRequestsMetrics.ageBucket(Duration.ofMinutes(10)));
        assertEquals("1_24h", PrivacyRequestsMetrics.ageBucket(Duration.ofHours(5)));
        assertEquals("1_7d", PrivacyRequestsMetrics.ageBucket(Duration.ofDays(3)));
        assertEquals("7_30d", PrivacyRequestsMetrics.ageBucket(Duration.ofDays(14)));
        assertEquals("30d_plus", PrivacyRequestsMetrics.ageBucket(Duration.ofDays(45)));
        assertTrue(PrivacyRequestsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(PrivacyRequestsMetrics.isForbiddenLabelValue("EXPORT"));
        assertFalse(PrivacyRequestsMetrics.isForbiddenLabelValue("1_24h"));
    }

    private static Set<String> tagKeys(Meter.Id id) {
        Set<String> keys = new HashSet<>();
        id.getTags().forEach(t -> keys.add(t.getKey()));
        return keys;
    }

    private static boolean containsUuid(String value) {
        return value != null
                && value.matches("(?s).*[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}.*");
    }
}
