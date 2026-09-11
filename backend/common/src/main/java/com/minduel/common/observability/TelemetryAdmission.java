package com.minduel.common.observability;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;

/** Bounded admission for optional telemetry before export to the collector. */
public final class TelemetryAdmission {
    public static final int DEFAULT_MAX_ACTIVE_SERIES = 10_000;
    public static final int DEFAULT_MAX_LABELS = 8;
    public static final int DEFAULT_LOGS_PER_SECOND = 1_000;
    public static final int DEFAULT_LOG_BURST = 2_000;
    public static final Duration DEFAULT_SERIES_TTL = Duration.ofMinutes(10);

    private final Clock clock;
    private final int maximumActiveSeries;
    private final int maximumLabels;
    private final int logsPerSecond;
    private final int logBurst;
    private final Duration seriesTtl;
    private final Map<String, Instant> series = new HashMap<>();
    private Instant logWindowStarted;
    private int logEvents;

    public TelemetryAdmission(Clock clock) {
        this(
                clock,
                DEFAULT_MAX_ACTIVE_SERIES,
                DEFAULT_MAX_LABELS,
                DEFAULT_LOGS_PER_SECOND,
                DEFAULT_LOG_BURST,
                DEFAULT_SERIES_TTL);
    }

    public TelemetryAdmission(
            Clock clock,
            int maximumActiveSeries,
            int maximumLabels,
            int logsPerSecond,
            int logBurst,
            Duration seriesTtl) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.seriesTtl = Objects.requireNonNull(seriesTtl, "seriesTtl");
        if (maximumActiveSeries < 1
                || maximumLabels < 1
                || logsPerSecond < 1
                || logBurst < logsPerSecond
                || seriesTtl.isZero()
                || seriesTtl.isNegative()) {
            throw new IllegalArgumentException("telemetry bounds are invalid");
        }
        this.maximumActiveSeries = maximumActiveSeries;
        this.maximumLabels = maximumLabels;
        this.logsPerSecond = logsPerSecond;
        this.logBurst = logBurst;
        this.logWindowStarted = clock.instant();
    }

    public synchronized boolean admitMetricSeries(String seriesKey, Map<String, String> labels) {
        Objects.requireNonNull(seriesKey, "seriesKey");
        Objects.requireNonNull(labels, "labels");
        Instant now = clock.instant();
        pruneSeries(now);
        if (seriesKey.isBlank() || labels.size() > maximumLabels) {
            return false;
        }
        if (!series.containsKey(seriesKey) && series.size() >= maximumActiveSeries) {
            return false;
        }
        series.put(seriesKey, now.plus(seriesTtl));
        return true;
    }

    public synchronized boolean admitLog(boolean securityCritical) {
        Instant now = clock.instant();
        if (!now.isBefore(logWindowStarted.plusSeconds(1))) {
            logWindowStarted = now;
            logEvents = 0;
        }
        int limit = securityCritical ? logBurst : logsPerSecond;
        if (logEvents >= limit) {
            return false;
        }
        logEvents++;
        return true;
    }

    public boolean sampleTrace(String traceId, boolean securityOrError) {
        Objects.requireNonNull(traceId, "traceId");
        return securityOrError || Math.floorMod(traceId.hashCode(), 100) < 5;
    }

    public synchronized int retainedSeriesCount() {
        pruneSeries(clock.instant());
        return series.size();
    }

    private void pruneSeries(Instant now) {
        Iterator<Instant> iterator = series.values().iterator();
        while (iterator.hasNext()) {
            if (!iterator.next().isAfter(now)) {
                iterator.remove();
            }
        }
    }
}
