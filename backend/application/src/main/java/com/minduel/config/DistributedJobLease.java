package com.minduel.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Cluster-wide, crash-safe lease based on a PostgreSQL transaction advisory lock. */
@Component
final class DistributedJobLease {
    private static final String NAMESPACE = "minduel.background.";
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final MeterRegistry metrics;
    private final Clock clock;
    private final ConcurrentMap<String, AtomicLong> lastSuccess = new ConcurrentHashMap<>();

    DistributedJobLease(
            JdbcTemplate jdbc, PlatformTransactionManager transactionManager, MeterRegistry metrics, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.transactions = new TransactionTemplate(Objects.requireNonNull(transactionManager));
        this.metrics = Objects.requireNonNull(metrics);
        this.clock = Objects.requireNonNull(clock);
    }

    boolean run(String jobName, Runnable task) {
        if (jobName == null || !jobName.matches("[a-z0-9.-]{1,80}")) {
            throw new IllegalArgumentException("jobName must be a bounded stable identifier");
        }
        Objects.requireNonNull(task, "task");
        AtomicLong lastSuccessEpoch = lastSuccess.computeIfAbsent(jobName, this::registerLastSuccessGauge);
        Timer.Sample timer = Timer.start(metrics);
        try {
            boolean executed = Boolean.TRUE.equals(transactions.execute(status -> {
                Boolean acquired = jdbc.queryForObject(
                        "SELECT pg_try_advisory_xact_lock(hashtextextended(?, 0))", Boolean.class, NAMESPACE + jobName);
                if (!Boolean.TRUE.equals(acquired)) return false;
                task.run();
                return true;
            }));
            String outcome = executed ? "success" : "lease_skipped";
            metrics.counter("minduel.background.job.runs", "job", jobName, "outcome", outcome)
                    .increment();
            timer.stop(Timer.builder("minduel.background.job.duration")
                    .tag("job", jobName)
                    .tag("outcome", outcome)
                    .register(metrics));
            if (executed) lastSuccessEpoch.set(clock.instant().getEpochSecond());
            return executed;
        } catch (RuntimeException failure) {
            metrics.counter("minduel.background.job.runs", "job", jobName, "outcome", "failure")
                    .increment();
            timer.stop(Timer.builder("minduel.background.job.duration")
                    .tag("job", jobName)
                    .tag("outcome", "failure")
                    .register(metrics));
            throw failure;
        }
    }

    private AtomicLong registerLastSuccessGauge(String jobName) {
        AtomicLong value = new AtomicLong();
        Gauge.builder("minduel.background.job.last.success.epoch", value, AtomicLong::get)
                .tag("job", jobName)
                .description("Epoch second of the most recent successful leased background run")
                .register(metrics);
        return value;
    }
}
