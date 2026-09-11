package com.minduel.privacy.infrastructure.persistence;

import com.minduel.privacy.domain.PrivacyRequest;
import com.minduel.privacy.domain.PrivacyRequestRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.Timestamp;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PrivacyRequestRepositoryAdapter implements PrivacyRequestRepository {
    private final SpringDataPrivacyRequestRepository requests;
    private final JdbcTemplate jdbc;

    PrivacyRequestRepositoryAdapter(SpringDataPrivacyRequestRepository requests, JdbcTemplate jdbc) {
        this.requests = requests;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public PrivacyRequest submit(PrivacyRequest request) {
        return toDomain(requests.saveAndFlush(new PrivacyRequestEntity(
                request.id(),
                request.accountId(),
                request.type(),
                request.status(),
                request.requestedAt(),
                request.dueAt(),
                request.completedAt(),
                request.exportObjectKey(),
                request.expiresAt(),
                request.retainedScope(),
                request.version())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PrivacyRequest> findById(UUID id) {
        return requests.findById(id).map(PrivacyRequestRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PrivacyRequest> findAccountRequests(UUID accountId) {
        return requests.findByAccountIdOrderByRequestedAtDesc(accountId).stream()
                .map(PrivacyRequestRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PrivacyRequest> findActiveDeletion(UUID accountId) {
        return requests.findActiveDeletion(accountId).map(PrivacyRequestRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PrivacyRequest> findDueQueue(String type, String status, Instant dueBefore, int limit) {
        if (limit < 1 || limit > 100) throw new IllegalArgumentException("limit must be 1..100");
        return requests.findDueQueue(type, status, dueBefore, limit).stream()
                .map(PrivacyRequestRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public Optional<PrivacyRequest> transition(
            UUID id,
            long expectedVersion,
            String expectedStatus,
            String nextStatus,
            Instant completedAt,
            String exportObjectKey,
            Instant expiresAt,
            List<String> retainedScope) {
        int updated = requests.transitionIfCurrent(
                        id,
                        expectedVersion,
                        expectedStatus,
                        nextStatus,
                        completedAt,
                        exportObjectKey,
                        expiresAt,
                        toJsonArray(retainedScope));
        return updated == 1 ? requests.findById(id).map(PrivacyRequestRepositoryAdapter::toDomain) : Optional.empty();
    }

    @Override
    @Transactional
    public Optional<JobFailure> recordJobFailure(
            UUID id, long expectedVersion, String expectedStatus, Instant failedAt, String errorCode) {
        String boundedCode = errorCode == null ? "unknown" : errorCode.replaceAll("[^A-Za-z0-9._-]", "_");
        if (boundedCode.length() > 100) boundedCode = boundedCode.substring(0, 100);
        return jdbc.query(
                """
                UPDATE minduel.privacy_request
                   SET job_attempts = job_attempts + 1,
                       last_error_code = ?,
                       next_attempt_at = CASE WHEN job_attempts + 1 >= 5 THEN NULL
                           ELSE CAST(? AS timestamptz)
                                + make_interval(secs => LEAST(60, (2 * power(2, LEAST(job_attempts, 5)))::integer)) END,
                       dead_lettered_at = CASE WHEN job_attempts + 1 >= 5
                           THEN CAST(? AS timestamptz) ELSE NULL END,
                       status = CASE WHEN job_attempts + 1 >= 5 THEN 'FAILED' ELSE status END,
                       completed_at = CASE WHEN job_attempts + 1 >= 5
                           THEN CAST(? AS timestamptz) ELSE completed_at END,
                       version = version + 1
                 WHERE id = ? AND version = ? AND status = ?
                 RETURNING job_attempts, status = 'FAILED' AS dead_lettered, next_attempt_at
                """,
                result -> result.next()
                        ? Optional.of(new JobFailure(
                                result.getInt("job_attempts"),
                                result.getBoolean("dead_lettered"),
                                result.getTimestamp("next_attempt_at") == null
                                        ? null
                                        : result.getTimestamp("next_attempt_at").toInstant()))
                        : Optional.empty(),
                boundedCode,
                Timestamp.from(failedAt),
                Timestamp.from(failedAt),
                Timestamp.from(failedAt),
                id,
                expectedVersion,
                expectedStatus);
    }

    private static PrivacyRequest toDomain(PrivacyRequestEntity entity) {
        return new PrivacyRequest(
                Objects.requireNonNull(entity.getId(), "id"),
                entity.getAccountId(),
                entity.getType(),
                entity.getStatus(),
                entity.getRequestedAt(),
                entity.getDueAt(),
                entity.getCompletedAt(),
                entity.getExportObjectKey(),
                entity.getExpiresAt(),
                entity.getRetainedScope(),
                entity.getVersion());
    }

    private static String toJsonArray(List<String> retainedScope) {
        if (retainedScope == null) {
            return "[]";
        }
        return retainedScope.stream()
                .map(value -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "[", "]"));
    }
}
