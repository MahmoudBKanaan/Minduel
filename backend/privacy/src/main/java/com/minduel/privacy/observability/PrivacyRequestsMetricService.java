package com.minduel.privacy.observability;

import com.minduel.privacy.domain.PrivacyRequest;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link PrivacyRequestsMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Never tags account IDs or export object keys.
 */
@Service
public final class PrivacyRequestsMetricService {
    private final MeterRegistry registry;

    public PrivacyRequestsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String type, String status, String ageBucket) {
        String typeLabel = PrivacyRequestsMetrics.type(type);
        String statusLabel = PrivacyRequestsMetrics.status(status);
        String ageLabel = safeAgeBucket(ageBucket);

        Tags tags = Tags.of(
                PrivacyRequestsMetrics.LABEL_TYPE,
                typeLabel,
                PrivacyRequestsMetrics.LABEL_STATUS,
                statusLabel,
                PrivacyRequestsMetrics.LABEL_AGE_BUCKET,
                ageLabel);
        Counter.builder(PrivacyRequestsMetrics.METRIC_NAME)
                .description("Privacy export/deletion request samples")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(String type, String status, Duration age) {
        record(type, status, PrivacyRequestsMetrics.ageBucket(age));
    }

    public void record(PrivacyRequest request, Instant now) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(now, "now");
        Duration age = Duration.between(request.requestedAt(), now);
        record(request.type(), request.status(), age);
    }

    private static String safeAgeBucket(String raw) {
        if (raw == null || raw.isBlank() || PrivacyRequestsMetrics.isForbiddenLabelValue(raw)) {
            return PrivacyRequestsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "0_1h", "1_24h", "1_7d", "7_30d", "30d_plus", "unknown" -> raw;
            default -> PrivacyRequestsMetrics.UNKNOWN;
        };
    }
}
