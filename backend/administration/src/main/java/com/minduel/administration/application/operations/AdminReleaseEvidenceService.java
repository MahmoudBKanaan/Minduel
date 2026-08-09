package com.minduel.administration.application.operations;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationException;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Append-only versioned release evidence views and submissions. */
public class AdminReleaseEvidenceService {
    private static final Set<String> STATUSES = Set.of("COLLECTED", "PASSED", "FAILED", "WAIVED");
    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final Clock clock;

    public AdminReleaseEvidenceService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            Clock clock) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public List<Map<String, Object>> list(AdminOperationContext context, String releaseKey, String status, int limit) {
        requireRead(context);
        List<Map<String, Object>> rows = jdbc
                .queryForList(
                        """
                        SELECT id, release_key, evidence_type, title, status, source_ref, summary,
                               evidence_version, collected_by, collected_at, correlation_id
                          FROM minduel.release_evidence
                         WHERE (CAST(:releaseKey AS varchar) IS NULL
                                OR release_key=CAST(:releaseKey AS varchar))
                           AND (CAST(:status AS varchar) IS NULL OR status=CAST(:status AS varchar))
                      ORDER BY collected_at DESC LIMIT :limit
                        """,
                        new MapSqlParameterSource()
                                .addValue("releaseKey", nullable(releaseKey, 80, "releaseKey"))
                                .addValue("status", optionalStatus(status))
                                .addValue("limit", Math.max(1, Math.min(limit, 200))))
                .stream()
                .map(AdminReleaseEvidenceService::camelize)
                .toList();
        audit.read(context, "RELEASE_EVIDENCE_LIST", "RELEASE_EVIDENCE", null);
        return rows;
    }

    @Transactional
    public Map<String, Object> detail(AdminOperationContext context, UUID evidenceId) {
        requireRead(context);
        Map<String, Object> result = find(evidenceId);
        audit.read(context, "RELEASE_EVIDENCE_READ", "RELEASE_EVIDENCE", evidenceId);
        return result;
    }

    @Transactional
    public Map<String, Object> append(
            AdminOperationContext context,
            String releaseKey,
            String evidenceType,
            String title,
            String status,
            String sourceRef,
            String summary,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.RELEASE_EVIDENCE_WRITE);
        String release = required(releaseKey, 80, "releaseKey");
        String type = required(evidenceType, 60, "evidenceType");
        jdbc.queryForObject(
                "SELECT pg_advisory_xact_lock(hashtext(:lockKey))",
                Map.of("lockKey", release + ':' + type),
                Object.class);
        Long version = jdbc.queryForObject("""
                SELECT COALESCE(max(evidence_version), 0) + 1
                  FROM minduel.release_evidence WHERE release_key=:releaseKey AND evidence_type=:evidenceType
                """, Map.of("releaseKey", release, "evidenceType", type), Long.class);
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO minduel.release_evidence (
                    id, release_key, evidence_type, title, status, source_ref, summary,
                    evidence_version, collected_by, collected_at, correlation_id
                ) VALUES (
                    :id, :releaseKey, :evidenceType, :title, :status, :sourceRef, :summary,
                    :version, :actor, :now, :correlationId
                )
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("releaseKey", release)
                        .addValue("evidenceType", type)
                        .addValue("title", required(title, 200, "title"))
                        .addValue("status", status(status))
                        .addValue("sourceRef", required(sourceRef, 500, "sourceRef"))
                        .addValue("summary", required(summary, 2000, "summary"))
                        .addValue("version", version)
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(clock.instant()))
                        .addValue("correlationId", context.correlationId()));
        Map<String, Object> after = find(id);
        audit.write(
                context,
                "RELEASE_EVIDENCE_APPEND",
                "RELEASE_EVIDENCE",
                id,
                null,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    private void requireRead(AdminOperationContext context) {
        try {
            authorization.require(context.actor(), AdminPermission.OPERATIONS_READ);
        } catch (AdminAuthorizationException exception) {
            authorization.require(context.actor(), AdminPermission.AUDIT_READ);
        }
    }

    private Map<String, Object> find(UUID id) {
        try {
            return camelize(jdbc.queryForMap("""
                    SELECT id, release_key, evidence_type, title, status, source_ref, summary,
                           evidence_version, collected_by, collected_at, correlation_id
                      FROM minduel.release_evidence WHERE id=:id
                    """, Map.of("id", id)));
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("release evidence not found");
        }
    }

    private static String optionalStatus(String value) {
        return value == null || value.isBlank() ? null : status(value);
    }

    private static String status(String value) {
        String result = required(value, 20, "status").toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(result)) throw new IllegalArgumentException("unsupported release evidence status");
        return result;
    }

    private static String nullable(String value, int maximum, String name) {
        return value == null || value.isBlank() ? null : required(value, maximum, name);
    }

    private static String required(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.strip().length() > maximum)
            throw new IllegalArgumentException(name + " must contain 1.." + maximum + " characters");
        return value.strip();
    }

    private static Map<String, Object> camelize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> {
            StringBuilder camel = new StringBuilder();
            boolean upper = false;
            for (char character : key.toCharArray()) {
                if (character == '_') upper = true;
                else {
                    camel.append(upper ? Character.toUpperCase(character) : Character.toLowerCase(character));
                    upper = false;
                }
            }
            result.put(camel.toString(), value);
        });
        return result;
    }
}
