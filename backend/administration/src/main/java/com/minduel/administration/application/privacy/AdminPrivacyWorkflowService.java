package com.minduel.administration.application.privacy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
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

/** Authoritative privacy queue, verification, processor, exception and legal-hold workflows. */
public class AdminPrivacyWorkflowService {
    private static final Set<String> TYPES = Set.of("EXPORT", "DELETION");
    private static final Set<String> VERIFICATION = Set.of("NOT_STARTED", "PENDING", "VERIFIED", "FAILED", "EXPIRED");
    private static final Set<String> OPERATIONS = Set.of("DELETE", "EXPORT", "ANONYMISE", "CONFIRM");
    private static final Set<String> STEP_STATES = Set.of("REQUESTED", "PROCESSING", "COMPLETED", "FAILED");
    private static final Set<String> EXCEPTION_TYPES =
            Set.of("LEGAL_HOLD", "IDENTITY_VERIFICATION", "PROCESSOR_FAILURE", "STATUTORY_EXCEPTION", "MANUAL_REVIEW");

    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final ObjectMapper mapper;
    private final Clock clock;

    public AdminPrivacyWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper,
            Clock clock) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.audit = audit;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional
    public List<Map<String, Object>> queue(
            AdminOperationContext context, String type, String status, String verificationStatus, int limit) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_READ);
        var p = new MapSqlParameterSource()
                .addValue("type", optional(type, TYPES, "type"))
                .addValue("status", optionalUpper(status))
                .addValue("verification", optional(verificationStatus, VERIFICATION, "verificationStatus"))
                .addValue("limit", Math.max(1, Math.min(limit, 200)));
        List<Map<String, Object>> result =
                jdbc.queryForList("""
                SELECT r.id, r.account_id, r.type, r.status, r.identity_verification_status,
                       r.requested_at, r.due_at, r.completed_at, r.expires_at, r.version,
                       count(DISTINCT p.id) AS processor_step_count,
                       count(DISTINCT p.id) FILTER (WHERE p.status='FAILED') AS failed_step_count,
                       count(DISTINCT e.id) FILTER (WHERE e.status='OPEN') AS open_exception_count
                  FROM minduel.privacy_request r
             LEFT JOIN minduel.processor_operation p ON p.privacy_request_id=r.id
             LEFT JOIN minduel.privacy_request_exception e ON e.privacy_request_id=r.id
                 WHERE (CAST(:type AS varchar) IS NULL OR r.type=CAST(:type AS varchar))
                   AND (CAST(:status AS varchar) IS NULL OR r.status=CAST(:status AS varchar))
                   AND (CAST(:verification AS varchar) IS NULL
                        OR r.identity_verification_status=CAST(:verification AS varchar))
              GROUP BY r.id
              ORDER BY r.due_at, r.requested_at
                 LIMIT :limit
                """, p).stream().map(this::normalize).toList();
        audit.read(context, "PRIVACY_QUEUE_READ", "PRIVACY_REQUEST_QUEUE", null);
        return result;
    }

    @Transactional
    public Map<String, Object> detail(AdminOperationContext context, UUID requestId) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_READ);
        Map<String, Object> result = detailInternal(requestId);
        audit.read(context, "PRIVACY_REQUEST_READ", "PRIVACY_REQUEST", requestId);
        return result;
    }

    @Transactional
    public Map<String, Object> setVerification(
            AdminOperationContext context,
            UUID requestId,
            long expectedVersion,
            String status,
            String method,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        String next = allowed(status, VERIFICATION, "verificationStatus");
        Map<String, Object> before = request(requestId);
        boolean verified = "VERIFIED".equals(next);
        if (verified && (method == null || method.isBlank())) {
            throw new IllegalArgumentException("verificationMethod is required when verified");
        }
        int changed = jdbc.update(
                """
                UPDATE minduel.privacy_request
                   SET identity_verification_status=:status,
                       identity_verification_method=:method,
                       identity_verified_at=:verifiedAt,
                       identity_verified_by=:verifiedBy,
                       version=version+1
                 WHERE id=:id AND version=:version
                """,
                new MapSqlParameterSource()
                        .addValue("status", next)
                        .addValue("method", nullable(method, 40, "verificationMethod"))
                        .addValue("verifiedAt", verified ? java.sql.Timestamp.from(clock.instant()) : null)
                        .addValue("verifiedBy", verified ? context.actor().administratorId() : null)
                        .addValue("id", requestId)
                        .addValue("version", expectedVersion));
        requireChanged(changed, "privacy request version changed");
        Map<String, Object> after = request(requestId);
        audit.write(
                context,
                "PRIVACY_IDENTITY_VERIFICATION_SET",
                "PRIVACY_REQUEST",
                requestId,
                before,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> startProcessing(
            AdminOperationContext context, UUID requestId, long expectedVersion, String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        Map<String, Object> before = request(requestId);
        if (!"VERIFIED".equals(before.get("identityVerificationStatus"))) {
            throw new IllegalStateException("verified identity is required before processing");
        }
        int changed = jdbc.update(
                """
                UPDATE minduel.privacy_request SET status='PROCESSING', version=version+1
                 WHERE id=:id AND version=:version AND status IN ('REQUESTED','RESTRICTED')
                """, new MapSqlParameterSource().addValue("id", requestId).addValue("version", expectedVersion));
        requireChanged(changed, "privacy request cannot enter processing");
        Map<String, Object> after = request(requestId);
        audit.write(
                context,
                "PRIVACY_PROCESSING_START",
                "PRIVACY_REQUEST",
                requestId,
                before,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> createProcessorStep(
            AdminOperationContext context,
            UUID requestId,
            long expectedVersion,
            String processorKey,
            String operation,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        claimPrivacyRequest(requestId, expectedVersion);
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO minduel.processor_operation
                    (id, privacy_request_id, processor_key, operation, status, requested_at)
                VALUES (:id, :requestId, :processorKey, :operation, 'REQUESTED', :now)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("requestId", requestId)
                        .addValue("processorKey", required(processorKey, 80, "processorKey"))
                        .addValue("operation", allowed(operation, OPERATIONS, "operation"))
                        .addValue("now", java.sql.Timestamp.from(clock.instant())));
        Map<String, Object> after = processorStep(requestId, id);
        audit.write(
                context,
                "PRIVACY_PROCESSOR_STEP_CREATE",
                "PROCESSOR_OPERATION",
                id,
                null,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> updateProcessorStep(
            AdminOperationContext context,
            UUID requestId,
            UUID stepId,
            long expectedVersion,
            String status,
            String evidenceRef,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        String next = allowed(status, STEP_STATES, "status");
        Map<String, Object> before = processorStep(requestId, stepId);
        boolean terminal = Set.of("COMPLETED", "FAILED").contains(next);
        int changed = jdbc.update(
                """
                UPDATE minduel.processor_operation
                   SET status=:status, completed_at=:completedAt, evidence_ref=:evidence, version=version+1
                 WHERE id=:id AND privacy_request_id=:requestId AND version=:version
                   AND status NOT IN ('COMPLETED','FAILED')
                """,
                new MapSqlParameterSource()
                        .addValue("status", next)
                        .addValue("completedAt", terminal ? java.sql.Timestamp.from(clock.instant()) : null)
                        .addValue("evidence", nullable(evidenceRef, 255, "evidenceRef"))
                        .addValue("id", stepId)
                        .addValue("requestId", requestId)
                        .addValue("version", expectedVersion));
        requireChanged(changed, "processor step version changed or step is terminal");
        Map<String, Object> after = processorStep(requestId, stepId);
        audit.write(
                context,
                "PRIVACY_PROCESSOR_STEP_UPDATE",
                "PROCESSOR_OPERATION",
                stepId,
                before,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> addException(
            AdminOperationContext context,
            UUID requestId,
            long expectedVersion,
            String type,
            String reason,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        claimPrivacyRequest(requestId, expectedVersion);
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO minduel.privacy_request_exception
                    (id, privacy_request_id, exception_type, reason, created_by, created_at)
                VALUES (:id, :requestId, :type, :reason, :actor, :now)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("requestId", requestId)
                        .addValue("type", allowed(type, EXCEPTION_TYPES, "exceptionType"))
                        .addValue("reason", required(reason, 1000, "reason"))
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(clock.instant())));
        Map<String, Object> after = exception(requestId, id);
        audit.write(
                context,
                "PRIVACY_EXCEPTION_CREATE",
                "PRIVACY_EXCEPTION",
                id,
                null,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> resolveException(
            AdminOperationContext context,
            UUID requestId,
            UUID exceptionId,
            long expectedVersion,
            String resolution,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        Map<String, Object> before = exception(requestId, exceptionId);
        int changed = jdbc.update(
                """
                UPDATE minduel.privacy_request_exception
                   SET status='RESOLVED', resolved_by=:actor, resolved_at=:now,
                       resolution_reason=:resolution, version=version+1
                 WHERE id=:id AND privacy_request_id=:requestId AND status='OPEN' AND version=:version
                """,
                new MapSqlParameterSource()
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(clock.instant()))
                        .addValue("resolution", required(resolution, 1000, "resolution"))
                        .addValue("id", exceptionId)
                        .addValue("requestId", requestId)
                        .addValue("version", expectedVersion));
        requireChanged(changed, "privacy exception version changed or exception is resolved");
        Map<String, Object> after = exception(requestId, exceptionId);
        audit.write(
                context,
                "PRIVACY_EXCEPTION_RESOLVE",
                "PRIVACY_EXCEPTION",
                exceptionId,
                before,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> complete(
            AdminOperationContext context,
            UUID requestId,
            long expectedVersion,
            String exportObjectKey,
            Instant expiresAt,
            List<String> retainedScope,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        Map<String, Object> before = request(requestId);
        if (!"VERIFIED".equals(before.get("identityVerificationStatus"))) {
            throw new IllegalStateException("verified identity is required for completion");
        }
        Long stepCount = jdbc.queryForObject(
                "SELECT count(*) FROM minduel.processor_operation WHERE privacy_request_id=:id",
                Map.of("id", requestId),
                Long.class);
        if (stepCount == null || stepCount == 0) {
            throw new IllegalStateException("privacy request has no processor steps");
        }
        Long blockers = jdbc.queryForObject(
                """
                SELECT (SELECT count(*) FROM minduel.processor_operation
                         WHERE privacy_request_id=:id AND status <> 'COMPLETED')
                     + (SELECT count(*) FROM minduel.privacy_request_exception
                         WHERE privacy_request_id=:id AND status='OPEN')
                     + (SELECT count(*) FROM minduel.admin_legal_hold
                         WHERE status='ACTIVE'
                           AND (:requestScope = ANY(scope) OR :accountScope = ANY(scope)))
                """,
                new MapSqlParameterSource()
                        .addValue("id", requestId)
                        .addValue("requestScope", "privacy-request:" + requestId)
                        .addValue("accountScope", "account:" + before.get("accountId")),
                Long.class);
        if (blockers == null || blockers > 0)
            throw new IllegalStateException("privacy request has unresolved blockers");
        String type = String.valueOf(before.get("type"));
        String objectKey = nullable(exportObjectKey, 255, "exportObjectKey");
        if ("EXPORT".equals(type) && (objectKey == null || expiresAt == null)) {
            throw new IllegalArgumentException("exportObjectKey and expiresAt are required for export completion");
        }
        List<String> retained = retainedScope == null
                ? List.of()
                : retainedScope.stream()
                        .map(v -> required(v, 100, "retainedScope item"))
                        .distinct()
                        .limit(100)
                        .toList();
        int changed = jdbc.update(
                """
                UPDATE minduel.privacy_request
                   SET status=:status, completed_at=:now, export_object_key=:objectKey,
                       expires_at=:expiresAt, retained_scope=CAST(:retained AS jsonb), version=version+1
                 WHERE id=:id AND version=:version AND status='PROCESSING'
                """,
                new MapSqlParameterSource()
                        .addValue("status", "EXPORT".equals(type) ? "READY" : "COMPLETED")
                        .addValue("now", java.sql.Timestamp.from(clock.instant()))
                        .addValue("objectKey", objectKey)
                        .addValue("expiresAt", expiresAt == null ? null : java.sql.Timestamp.from(expiresAt))
                        .addValue("retained", json(retained))
                        .addValue("id", requestId)
                        .addValue("version", expectedVersion));
        requireChanged(changed, "privacy request cannot be completed");
        Map<String, Object> after = request(requestId);
        audit.write(
                context,
                "PRIVACY_REQUEST_COMPLETE",
                "PRIVACY_REQUEST",
                requestId,
                before,
                after,
                required(changeReason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public List<Map<String, Object>> holds(AdminOperationContext context, String status, int limit) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_READ);
        List<Map<String, Object>> rows = jdbc
                .queryForList(
                        """
                SELECT id, scope, authority_ref, starts_at, expires_at, next_review_at, status,
                       created_by, created_at, version
                  FROM minduel.admin_legal_hold
                 WHERE (CAST(:status AS varchar) IS NULL OR status=CAST(:status AS varchar))
              ORDER BY next_review_at LIMIT :limit
                """,
                        new MapSqlParameterSource()
                                .addValue("status", optionalUpper(status))
                                .addValue("limit", Math.max(1, Math.min(limit, 200))))
                .stream()
                .map(this::normalize)
                .toList();
        audit.read(context, "PRIVACY_HOLD_QUEUE_READ", "LEGAL_HOLD_QUEUE", null);
        return rows;
    }

    @Transactional
    public Map<String, Object> createHold(
            AdminOperationContext context,
            List<String> scope,
            String authorityRef,
            Instant startsAt,
            Instant expiresAt,
            Instant nextReviewAt,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        List<String> normalized = scope == null
                ? List.of()
                : scope.stream()
                        .map(v -> required(v, 120, "scope item"))
                        .distinct()
                        .toList();
        if (normalized.isEmpty()
                || normalized.size() > 100
                || normalized.contains("*")
                || normalized.contains("GLOBAL")) {
            throw new IllegalArgumentException("legal-hold scope must contain 1..100 explicit objects");
        }
        UUID id = UUID.randomUUID();
        Instant start = startsAt == null ? clock.instant() : startsAt;
        jdbc.update(
                """
                INSERT INTO minduel.admin_legal_hold
                    (id, scope, authority_ref, starts_at, expires_at, next_review_at, created_by, created_at)
                VALUES (:id, :scope, :authority, :starts, :expires, :review, :actor, :now)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("scope", normalized.toArray(String[]::new))
                        .addValue("authority", required(authorityRef, 255, "authorityRef"))
                        .addValue("starts", java.sql.Timestamp.from(start))
                        .addValue("expires", java.sql.Timestamp.from(expiresAt))
                        .addValue("review", java.sql.Timestamp.from(nextReviewAt))
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(clock.instant())));
        appendHoldAudit(id, "CREATED", context, changeReason);
        Map<String, Object> after = hold(id);
        audit.write(
                context,
                "PRIVACY_HOLD_CREATE",
                "LEGAL_HOLD",
                id,
                null,
                after,
                required(changeReason, 255, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> reviewHold(
            AdminOperationContext context,
            UUID holdId,
            long expectedVersion,
            Instant nextReviewAt,
            String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        Map<String, Object> before = hold(holdId);
        int changed = jdbc.update(
                """
                UPDATE minduel.admin_legal_hold SET next_review_at=:review, version=version+1
                 WHERE id=:id AND version=:expectedVersion AND status='ACTIVE' AND :review <= expires_at
                """,
                new MapSqlParameterSource()
                        .addValue("review", java.sql.Timestamp.from(nextReviewAt))
                        .addValue("id", holdId)
                        .addValue("expectedVersion", expectedVersion));
        requireChanged(changed, "legal hold version changed, is not active, or review is after expiry");
        appendHoldAudit(holdId, "REVIEWED", context, changeReason);
        Map<String, Object> after = hold(holdId);
        audit.write(
                context,
                "PRIVACY_HOLD_REVIEW",
                "LEGAL_HOLD",
                holdId,
                before,
                after,
                required(changeReason, 255, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> releaseHold(
            AdminOperationContext context, UUID holdId, long expectedVersion, String changeReason) {
        authorization.require(context.actor(), AdminPermission.PRIVACY_WRITE);
        Map<String, Object> before = hold(holdId);
        requireChanged(
                jdbc.update(
                        "UPDATE minduel.admin_legal_hold SET status='RELEASED', version=version+1 "
                                + "WHERE id=:id AND version=:expectedVersion AND status='ACTIVE'",
                        Map.of("id", holdId, "expectedVersion", expectedVersion)),
                "legal hold version changed or hold is not active");
        appendHoldAudit(holdId, "RELEASED", context, changeReason);
        Map<String, Object> after = hold(holdId);
        audit.write(
                context,
                "PRIVACY_HOLD_RELEASE",
                "LEGAL_HOLD",
                holdId,
                before,
                after,
                required(changeReason, 255, "changeReason"));
        return after;
    }

    private void claimPrivacyRequest(UUID requestId, long expectedVersion) {
        requireChanged(
                jdbc.update(
                        "UPDATE minduel.privacy_request SET version=version+1 "
                                + "WHERE id=:id AND version=:expectedVersion AND status NOT IN ('READY','COMPLETED')",
                        Map.of("id", requestId, "expectedVersion", expectedVersion)),
                "privacy request version changed or request is terminal");
    }

    private Map<String, Object> detailInternal(UUID id) {
        Map<String, Object> result = new LinkedHashMap<>(request(id));
        result.put(
                "processorSteps",
                jdbc.queryForList("""
                SELECT id, processor_key, operation, status, requested_at, completed_at, evidence_ref, version
                  FROM minduel.processor_operation WHERE privacy_request_id=:id ORDER BY requested_at
                """, Map.of("id", id)).stream()
                        .map(this::normalize)
                        .toList());
        result.put(
                "exceptions",
                jdbc.queryForList("""
                SELECT id, exception_type, status, reason, created_by, created_at,
                       resolved_by, resolved_at, resolution_reason, version
                  FROM minduel.privacy_request_exception WHERE privacy_request_id=:id ORDER BY created_at
                """, Map.of("id", id)).stream()
                        .map(this::normalize)
                        .toList());
        return result;
    }

    private Map<String, Object> request(UUID id) {
        return one("""
                SELECT id, account_id, type, status, identity_verification_status,
                       identity_verification_method, identity_verified_at, identity_verified_by,
                       requested_at, due_at, completed_at, export_object_key, expires_at, retained_scope, version
                  FROM minduel.privacy_request WHERE id=:id
                """, Map.of("id", id), "privacy request not found");
    }

    private Map<String, Object> processorStep(UUID requestId, UUID id) {
        return one("""
                SELECT id, privacy_request_id, processor_key, operation, status,
                       requested_at, completed_at, evidence_ref, version
                  FROM minduel.processor_operation WHERE id=:id AND privacy_request_id=:requestId
                """, Map.of("id", id, "requestId", requestId), "processor step not found");
    }

    private Map<String, Object> exception(UUID requestId, UUID id) {
        return one("""
                SELECT id, privacy_request_id, exception_type, status, reason, created_by, created_at,
                       resolved_by, resolved_at, resolution_reason, version
                  FROM minduel.privacy_request_exception WHERE id=:id AND privacy_request_id=:requestId
                """, Map.of("id", id, "requestId", requestId), "privacy exception not found");
    }

    private Map<String, Object> hold(UUID id) {
        return one("""
                SELECT id, scope, authority_ref, starts_at, expires_at, next_review_at, status,
                       created_by, created_at, version
                  FROM minduel.admin_legal_hold WHERE id=:id
                """, Map.of("id", id), "legal hold not found");
    }

    private Map<String, Object> one(String sql, Map<String, ?> params, String message) {
        try {
            return normalize(jdbc.queryForMap(sql, params));
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException(message);
        }
    }

    private void appendHoldAudit(UUID id, String action, AdminOperationContext context, String reason) {
        jdbc.update(
                """
                INSERT INTO minduel.admin_legal_hold_audit
                    (id, legal_hold_id, action, actor_id, occurred_at, reason_ref)
                VALUES (:auditId, :id, :action, :actor, :now, :reason)
                """,
                new MapSqlParameterSource()
                        .addValue("auditId", UUID.randomUUID())
                        .addValue("id", id)
                        .addValue("action", action)
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(clock.instant()))
                        .addValue("reason", required(reason, 255, "changeReason")));
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("value cannot be serialized", exception);
        }
    }

    private Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(toCamel(key), normalizeValue(value)));
        return result;
    }

    private Object normalizeValue(Object value) {
        if (value instanceof java.sql.Array sqlArray) {
            try {
                Object array = sqlArray.getArray();
                return array instanceof Object[] elements ? Arrays.asList(elements) : array;
            } catch (SQLException exception) {
                throw new IllegalStateException("stored privacy array is invalid", exception);
            }
        }
        if (value != null
                && "org.postgresql.util.PGobject".equals(value.getClass().getName())) {
            try {
                return mapper.readValue(value.toString(), Object.class);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("stored privacy JSON is invalid", exception);
            }
        }
        return value;
    }

    private static String toCamel(String key) {
        StringBuilder value = new StringBuilder();
        boolean upper = false;
        for (char c : key.toCharArray()) {
            if (c == '_') upper = true;
            else {
                value.append(upper ? Character.toUpperCase(c) : Character.toLowerCase(c));
                upper = false;
            }
        }
        return value.toString();
    }

    private static String optionalUpper(String value) {
        return value == null || value.isBlank() ? null : value.strip().toUpperCase(Locale.ROOT);
    }

    private static String optional(String value, Set<String> values, String name) {
        return value == null || value.isBlank() ? null : allowed(value, values, name);
    }

    private static String allowed(String value, Set<String> values, String name) {
        String result = required(value, 60, name).toUpperCase(Locale.ROOT);
        if (!values.contains(result)) throw new IllegalArgumentException(name + " is unsupported");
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

    private static void requireChanged(int changed, String message) {
        if (changed != 1) throw new IllegalStateException(message);
    }
}
