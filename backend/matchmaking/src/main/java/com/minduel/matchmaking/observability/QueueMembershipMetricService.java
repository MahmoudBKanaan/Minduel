package com.minduel.matchmaking.observability;

import com.minduel.matchmaking.application.QueueMembership;
import com.minduel.matchmaking.domain.QueuePartition;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link QueueMembershipMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Never tags account IDs, membership IDs, vectors or full partition keys.
 */
@Service
public final class QueueMembershipMetricService {
    private final MeterRegistry registry;

    public QueueMembershipMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String language, String mode, String partitionBucket, String ageBucket) {
        String languageLabel = QueueMembershipMetrics.language(language);
        String modeLabel = QueueMembershipMetrics.mode(mode);
        String partitionLabel = safePartitionBucket(partitionBucket, languageLabel, modeLabel);
        String ageLabel = safeAgeBucket(ageBucket);

        Tags tags = Tags.of(
                QueueMembershipMetrics.LABEL_LANGUAGE,
                languageLabel,
                QueueMembershipMetrics.LABEL_MODE,
                modeLabel,
                QueueMembershipMetrics.LABEL_PARTITION_BUCKET,
                partitionLabel,
                QueueMembershipMetrics.LABEL_AGE_BUCKET,
                ageLabel);
        Counter.builder(QueueMembershipMetrics.METRIC_NAME)
                .description("Queue membership samples by language, mode, partition and age buckets")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(QueuePartition partition, Duration age) {
        Objects.requireNonNull(partition, "partition");
        record(
                partition.language(),
                partition.mode().name(),
                QueueMembershipMetrics.partitionBucket(partition),
                QueueMembershipMetrics.ageBucket(age));
    }

    public void record(QueueMembership membership, Instant now) {
        Objects.requireNonNull(membership, "membership");
        Objects.requireNonNull(now, "now");
        Duration age = Duration.between(membership.joinedAt(), now);
        record(membership.partition(), age);
    }

    private static String safePartitionBucket(String raw, String language, String mode) {
        if (raw == null || raw.isBlank() || QueueMembershipMetrics.isForbiddenLabelValue(raw)) {
            if (QueueMembershipMetrics.UNKNOWN.equals(language) || QueueMembershipMetrics.UNKNOWN.equals(mode)) {
                return QueueMembershipMetrics.UNKNOWN;
            }
            return language + "_" + mode;
        }
        // Only accept pre-bucketed form language_MODE
        if (raw.matches("^(en|ar)_(RANDOM|COMPETITION)$") || raw.equals(QueueMembershipMetrics.UNKNOWN)) {
            return raw;
        }
        return QueueMembershipMetrics.partitionBucket(language, mode, raw);
    }

    private static String safeAgeBucket(String raw) {
        if (raw == null || raw.isBlank() || QueueMembershipMetrics.isForbiddenLabelValue(raw)) {
            return QueueMembershipMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0_30s", "30_120s", "2_5m", "5m_plus", "unknown" -> raw;
            default -> QueueMembershipMetrics.UNKNOWN;
        };
    }
}
