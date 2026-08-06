package com.minduel.safety.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.domain.ReportReason;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tickets 2086–2087: emit representative {@code safety.reports} events and assert the allowed label
 * set (reason category, severity, status, SLA bucket) and absence of prohibited values (KB NFR-016 /
 * NFR-037 / §15).
 */
class SafetyReportsMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "reporterAccountId",
            "targetAccountId",
            "battleId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "note",
            "token",
            "noteCiphertext");

    private SimpleMeterRegistry registry;
    private SafetyReportsMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new SafetyReportsMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("safety.reports", SafetyReportsMetrics.METRIC_NAME);
        assertEquals(
                Set.of("reason_category", "severity", "status", "sla_bucket"), SafetyReportsMetrics.ALLOWED_LABELS);
        assertFalse(SafetyReportsMetrics.isAllowedLabel("accountId"));
        assertFalse(SafetyReportsMetrics.isAllowedLabel("report_note"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        service.record(ReportReason.HARASSMENT, "MEDIUM", "SUBMITTED", Duration.ofHours(1));
        service.record(ReportReason.THREAT, "CRITICAL", "TRIAGED", Duration.ofMinutes(5));
        service.record(ReportReason.THREAT, "CRITICAL", "INVESTIGATING", Duration.ofMinutes(20));
        service.record(ReportReason.SPAM, "LOW", "RESOLVED", Duration.ofHours(10));
        service.record(ReportReason.SELF_HARM_RISK, "HIGH", "SUBMITTED", Duration.ofMinutes(100));
        service.record(ReportReason.OTHER, "LOW", "DISMISSED", Duration.ofHours(80));

        service.record(
                "token=secret",
                "alias=Shadow",
                "report_note=private narrative",
                "account_id=550e8400-e29b-41d4-a716-446655440000");
        service.record("HARASSMENT", "MEDIUM", "SUBMITTED", "within_sla");
        service.record("THREAT", "CRITICAL", "TRIAGED", "breached");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(SafetyReportsMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(SafetyReportsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(SafetyReportsMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
                if (SafetyReportsMetrics.LABEL_SLA_BUCKET.equals(tag.getKey())) {
                    assertTrue(tag.getValue().matches("within_sla|near_breach|breached|unknown"), tag.toString());
                }
            }
        }
    }

    @Test
    void reasonSeverityStatusAndSlaAreAllowListed() {
        assertEquals("HARASSMENT", SafetyReportsMetrics.reasonCategory(ReportReason.HARASSMENT));
        assertEquals("unknown", SafetyReportsMetrics.reasonCategory("token=x"));
        assertEquals("CRITICAL", SafetyReportsMetrics.severity("critical"));
        assertEquals("unknown", SafetyReportsMetrics.severity("alias=x"));
        assertEquals("SUBMITTED", SafetyReportsMetrics.status("submitted"));
        assertEquals("unknown", SafetyReportsMetrics.status("report_note=x"));

        assertEquals("within_sla", SafetyReportsMetrics.slaBucket("CRITICAL", Duration.ofMinutes(5)));
        assertEquals("near_breach", SafetyReportsMetrics.slaBucket("CRITICAL", Duration.ofMinutes(12)));
        assertEquals("breached", SafetyReportsMetrics.slaBucket("CRITICAL", Duration.ofMinutes(20)));
        assertEquals("within_sla", SafetyReportsMetrics.slaBucket("LOW", Duration.ofHours(10)));
        assertEquals("breached", SafetyReportsMetrics.slaBucket("LOW", Duration.ofHours(80)));

        assertTrue(SafetyReportsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertTrue(SafetyReportsMetrics.isForbiddenLabelValue("report_note=harassment details"));
        assertFalse(SafetyReportsMetrics.isForbiddenLabelValue("HARASSMENT"));
        assertFalse(SafetyReportsMetrics.isForbiddenLabelValue("within_sla"));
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
