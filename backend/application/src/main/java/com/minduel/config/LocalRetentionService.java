package com.minduel.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Clock-driven local retention with a separate purpose-specific period for each data class. */
@Service
public class LocalRetentionService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final Path logDirectory;
    private final Duration questionExposure;
    private final Duration recentRematch;
    private final Duration logRetention;
    private final Duration reportNotes;
    private final Duration securityEvents;

    public LocalRetentionService(
            JdbcTemplate jdbc,
            ObjectMapper mapper,
            Clock clock,
            @Value("${minduel.retention.local-log-directory:${java.io.tmpdir}/minduel-logs}") String logDirectory,
            @Value("${minduel.retention.question-exposure:P30D}") Duration questionExposure,
            @Value("${minduel.retention.recent-rematch:P30D}") Duration recentRematch,
            @Value("${minduel.retention.logs:P7D}") Duration logRetention,
            @Value("${minduel.retention.report-notes:P90D}") Duration reportNotes,
            @Value("${minduel.retention.security-events:P365D}") Duration securityEvents) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
        this.logDirectory = Path.of(logDirectory).toAbsolutePath().normalize();
        this.questionExposure = positive(questionExposure, "question-exposure");
        this.recentRematch = positive(recentRematch, "recent-rematch");
        this.logRetention = positive(logRetention, "logs");
        this.reportNotes = positive(reportNotes, "report-notes");
        this.securityEvents = positive(securityEvents, "security-events");
    }

    @Transactional
    public RetentionResult apply() {
        Instant started = clock.instant();
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put(
                "questionExposuresDeleted",
                jdbc.update(
                        "DELETE FROM minduel.question_exposure WHERE exposed_at < ?",
                        timestamp(started.minus(questionExposure))));
        counts.put(
                "recentPairingsDeleted",
                jdbc.update(
                        "DELETE FROM minduel.recent_pairing WHERE paired_at < ?",
                        timestamp(started.minus(recentRematch))));
        counts.put(
                "reportNotesRedacted",
                jdbc.update(
                        "UPDATE minduel.report r SET note_ciphertext=NULL WHERE note_ciphertext IS NOT NULL "
                                + "AND status IN ('RESOLVED','DISMISSED') AND created_at < ? "
                                + "AND NOT minduel.report_is_legally_held(r.id, ?)",
                        timestamp(started.minus(reportNotes)),
                        timestamp(started)));
        counts.put("localLogsDeleted", deleteExpiredLogs(started.minus(logRetention)));
        Integer retainedSecurityEvents = jdbc.queryForObject(
                "SELECT count(*) FROM minduel.admin_audit_event WHERE occurred_at < ? "
                        + "AND (action LIKE 'AUTH%' OR action LIKE 'SESSION%' OR outcome IN ('FAILURE','DENIED'))",
                Integer.class, timestamp(started.minus(securityEvents)));
        // audit_event is intentionally append-only; expiry is implemented by reviewed partition
        // archival, never ad-hoc row deletion. This count makes due archival visible locally.
        counts.put("securityEventsAwaitingArchive", retainedSecurityEvents == null ? 0 : retainedSecurityEvents);
        Instant completed = clock.instant();
        jdbc.update(
                "INSERT INTO minduel.local_retention_run(id,started_at,completed_at,counts) VALUES (?,?,?,?::jsonb)",
                UUID.randomUUID(),
                timestamp(started),
                timestamp(completed),
                json(counts));
        return new RetentionResult(started, completed, Map.copyOf(counts));
    }

    private int deleteExpiredLogs(Instant cutoff) {
        if (!Files.isDirectory(logDirectory)) return 0;
        int deleted = 0;
        try (Stream<Path> files = Files.list(logDirectory)) {
            for (Path file : files.toList()) {
                Path normalized = file.toAbsolutePath().normalize();
                if (normalized.startsWith(logDirectory)
                        && Files.isRegularFile(normalized)
                        && normalized.getFileName().toString().endsWith(".log")
                        && Files.getLastModifiedTime(normalized).toInstant().isBefore(cutoff)
                        && Files.deleteIfExists(normalized)) {
                    deleted++;
                }
            }
            return deleted;
        } catch (IOException failure) {
            throw new IllegalStateException("Unable to apply local log retention", failure);
        }
    }

    private String json(Map<String, Integer> counts) {
        try {
            return mapper.writeValueAsString(counts);
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("Unable to record retention result", failure);
        }
    }

    private static java.sql.Timestamp timestamp(Instant instant) {
        return java.sql.Timestamp.from(instant);
    }

    private static Duration positive(Duration value, String name) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException("minduel.retention." + name + " must be positive");
        }
        return value;
    }

    public record RetentionResult(Instant startedAt, Instant completedAt, Map<String, Integer> counts) {}
}
