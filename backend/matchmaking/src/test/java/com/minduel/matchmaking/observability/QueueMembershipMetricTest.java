package com.minduel.matchmaking.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.QueueMembership;
import com.minduel.matchmaking.domain.QueuePartition;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2067: emit representative {@code queue.membership} events and assert the allowed label set
 * and absence of prohibited high-cardinality / sensitive values (KB NFR-016 / NFR-037).
 */
class QueueMembershipMetricTest {

    private static final Set<String> PROHIBITED_KEYS = Set.of(
            "accountId",
            "membershipId",
            "sessionId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "partition_key",
            "competitionVersionId");

    private SimpleMeterRegistry registry;
    private QueueMembershipMetricService service;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        service = new QueueMembershipMetricService(registry);
    }

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("queue.membership", QueueMembershipMetrics.METRIC_NAME);
        assertEquals(
                Set.of("language", "mode", "partition_bucket", "age_bucket"), QueueMembershipMetrics.ALLOWED_LABELS);
        assertTrue(QueueMembershipMetrics.isAllowedLabel("language"));
        assertFalse(QueueMembershipMetrics.isAllowedLabel("accountId"));
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        QueuePartition randomEn = QueuePartition.random("en", "protocol-v1", "sa-central");
        QueuePartition competitionAr = QueuePartition.competition(
                "ar", UUID.fromString("550e8400-e29b-41d4-a716-446655440000"), "protocol-v1", "sa-central");

        Instant t0 = Instant.parse("2026-07-01T12:00:00Z");
        service.record(randomEn, Duration.ofSeconds(5));
        service.record(randomEn, Duration.ofSeconds(90));
        service.record(competitionAr, Duration.ofMinutes(4));
        service.record(competitionAr, Duration.ofMinutes(12));

        QueueMembership membership = new QueueMembership(
                UUID.randomUUID(),
                UUID.randomUUID(),
                randomEn,
                t0,
                t0.plusSeconds(3),
                "join-key-2067",
                UUID.randomUUID());
        service.record(membership, t0.plusSeconds(20));

        service.record(
                "token=abc",
                "alias=ShadowKnight",
                "queue:en:COMPETITION:550e8400-e29b-41d4-a716-446655440000:p:r",
                "report_note=private narrative");
        service.record("en", "RANDOM", "en_RANDOM", "0_30s");
        service.record("ar", "COMPETITION", "ar_COMPETITION", "5m_plus");

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            assertEquals(QueueMembershipMetrics.METRIC_NAME, meter.getId().getName());
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(QueueMembershipMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(QueueMembershipMetrics.isForbiddenLabelValue(tag.getValue()), tag.toString());
                assertFalse(containsUuid(tag.getValue()), "UUID leaked: " + tag);
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("vector"), tag.toString());
            }
        }
    }

    @Test
    void partitionAndAgeBucketsStayLowCardinality() {
        UUID competitionId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        QueuePartition partition = QueuePartition.competition("en", competitionId, "protocol-v1", "sa-central");
        assertEquals("en_COMPETITION", QueueMembershipMetrics.partitionBucket(partition));
        assertFalse(QueueMembershipMetrics.partitionBucket(partition).contains(competitionId.toString()));
        assertEquals("0_30s", QueueMembershipMetrics.ageBucket(Duration.ofSeconds(10)));
        assertEquals("30_120s", QueueMembershipMetrics.ageBucket(Duration.ofSeconds(45)));
        assertEquals("2_5m", QueueMembershipMetrics.ageBucket(Duration.ofMinutes(3)));
        assertEquals("5m_plus", QueueMembershipMetrics.ageBucket(Duration.ofMinutes(10)));
        assertTrue(QueueMembershipMetrics.isForbiddenLabelValue(
                "queue:en:COMPETITION:550e8400-e29b-41d4-a716-446655440000:p:r"));
        assertTrue(QueueMembershipMetrics.isForbiddenLabelValue("affinity_vector=[0.1]"));
        assertFalse(QueueMembershipMetrics.isForbiddenLabelValue("en_RANDOM"));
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
