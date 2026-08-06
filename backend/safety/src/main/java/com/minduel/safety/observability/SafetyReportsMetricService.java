package com.minduel.safety.observability;

import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportReason;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Instruments {@link SafetyReportsMetrics#METRIC_NAME} with allow-listed labels only (KB NFR-016 /
 * NFR-037). Never tags account IDs, report notes or free-text narratives.
 */
@Service
public final class SafetyReportsMetricService {
    private final MeterRegistry registry;

    public SafetyReportsMetricService(MeterRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    public void record(String reasonCategory, String severity, String status, String slaBucket) {
        String reason = SafetyReportsMetrics.reasonCategory(reasonCategory);
        String sev = SafetyReportsMetrics.severity(severity);
        String st = SafetyReportsMetrics.status(status);
        String sla = safeSlaBucket(slaBucket);

        Tags tags = Tags.of(
                SafetyReportsMetrics.LABEL_REASON_CATEGORY,
                reason,
                SafetyReportsMetrics.LABEL_SEVERITY,
                sev,
                SafetyReportsMetrics.LABEL_STATUS,
                st,
                SafetyReportsMetrics.LABEL_SLA_BUCKET,
                sla);
        Counter.builder(SafetyReportsMetrics.METRIC_NAME)
                .description("Safety report samples by reason, severity, status and SLA bucket")
                .tags(tags)
                .register(registry)
                .increment();
    }

    public void record(ReportReason reason, String severity, String status, Duration age) {
        String sev = SafetyReportsMetrics.severity(severity);
        record(
                SafetyReportsMetrics.reasonCategory(reason),
                sev,
                SafetyReportsMetrics.status(status),
                SafetyReportsMetrics.slaBucket(sev, age));
    }

    public void record(Report report, Instant now) {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(now, "now");
        Duration age = Duration.between(report.createdAt(), now);
        ReportReason reason;
        try {
            reason = ReportReason.fromCode(report.reasonCode());
        } catch (RuntimeException ex) {
            reason = null;
        }
        record(
                reason != null ? reason.code() : report.reasonCode(),
                report.severity(),
                report.status(),
                SafetyReportsMetrics.slaBucket(report.severity(), age));
    }

    private static String safeSlaBucket(String raw) {
        if (raw == null || raw.isBlank() || SafetyReportsMetrics.isForbiddenLabelValue(raw)) {
            return SafetyReportsMetrics.UNKNOWN;
        }
        return switch (raw) {
            case "within_sla", "near_breach", "breached", "unknown" -> raw;
            default -> SafetyReportsMetrics.UNKNOWN;
        };
    }
}
