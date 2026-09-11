package com.minduel.administration.application.operations;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Privacy-safe local operations projections backed by PostgreSQL and approved Redis summaries. */
public class AdminOperationsWorkflowService {
    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final AdminOperationalHealthProbe healthProbe;
    private final Clock clock;

    public AdminOperationsWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            AdminOperationalHealthProbe healthProbe,
            Clock clock) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.audit = audit;
        this.healthProbe = healthProbe;
        this.clock = clock;
    }

    @Transactional
    public Map<String, Object> status(AdminOperationContext context) {
        authorization.require(context.actor(), AdminPermission.OPERATIONS_READ);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", clock.instant());
        result.put("health", healthInternal());
        result.put("queues", queueInternal());
        result.put("media", mediaInternal());
        result.put("retention", retentionInternal());
        result.put("releaseEvidence", releaseEvidenceInternal());
        audit.read(context, "OPERATIONS_STATUS_READ", "OPERATIONS_STATUS", null);
        return result;
    }

    @Transactional
    public Map<String, Object> health(AdminOperationContext context) {
        authorization.require(context.actor(), AdminPermission.OPERATIONS_READ);
        Map<String, Object> result = healthInternal();
        audit.read(context, "OPERATIONS_HEALTH_READ", "OPERATIONS_HEALTH", null);
        return result;
    }

    @Transactional
    public Map<String, Object> queues(AdminOperationContext context) {
        authorization.require(context.actor(), AdminPermission.OPERATIONS_READ);
        Map<String, Object> result = queueInternal();
        audit.read(context, "OPERATIONS_QUEUE_SUMMARY_READ", "QUEUE_SUMMARY", null);
        return result;
    }

    @Transactional
    public Map<String, Object> media(AdminOperationContext context) {
        authorization.require(context.actor(), AdminPermission.OPERATIONS_READ);
        Map<String, Object> result = mediaInternal();
        audit.read(context, "OPERATIONS_MEDIA_SUMMARY_READ", "MEDIA_SUMMARY", null);
        return result;
    }

    @Transactional
    public Map<String, Object> retention(AdminOperationContext context) {
        authorization.require(context.actor(), AdminPermission.OPERATIONS_READ);
        Map<String, Object> result = retentionInternal();
        audit.read(context, "OPERATIONS_RETENTION_SUMMARY_READ", "RETENTION_SUMMARY", null);
        return result;
    }

    private Map<String, Object> healthInternal() {
        Map<String, Object> result = new LinkedHashMap<>(healthProbe.snapshot());
        result.put("generatedAt", clock.instant());
        result.put(
                "applicationInstances",
                grouped("SELECT state AS key, count(*) AS value FROM minduel.application_instance GROUP BY state"));
        result.put("outbox", one("""
                        SELECT count(*) FILTER (WHERE published_at IS NULL) AS pending,
                               count(*) FILTER (WHERE published_at IS NULL AND dead_lettered_at IS NULL
                                   AND available_at <= :now) AS ready,
                               count(*) FILTER (WHERE dead_lettered_at IS NOT NULL) AS dead_letter,
                               max(created_at) FILTER (WHERE published_at IS NULL) AS newest_pending_at
                          FROM minduel.outbox_event
                        """));
        boolean healthy = result.entrySet().stream()
                .filter(entry -> entry.getKey().endsWith("Healthy"))
                .allMatch(entry -> Boolean.TRUE.equals(entry.getValue()));
        result.put("status", healthy ? "HEALTHY" : "DEGRADED");
        return result;
    }

    private Map<String, Object> queueInternal() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", clock.instant());
        result.put("ephemeral", healthProbe.snapshot().getOrDefault("queueMembershipCount", 0L));
        result.put(
                "reservationsByState",
                grouped("SELECT state AS key, count(*) AS value FROM minduel.match_reservation GROUP BY state"));
        result.put("reservationsByMode", grouped("""
                        SELECT mode AS key, count(*) AS value FROM minduel.match_reservation
                         WHERE state IN ('RESERVED','ACCEPTED') GROUP BY mode
                        """));
        result.put("timing", one("""
                        SELECT count(*) FILTER (WHERE state IN ('RESERVED','ACCEPTED')) AS active_reservations,
                               count(*) FILTER (WHERE state IN ('RESERVED','ACCEPTED') AND expires_at <= :now)
                                   AS overdue_reservations,
                               min(reserved_at) FILTER (WHERE state IN ('RESERVED','ACCEPTED')) AS oldest_active_at
                          FROM minduel.match_reservation
                        """));
        return result;
    }

    private Map<String, Object> mediaInternal() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", clock.instant());
        result.put("rooms", one("""
                        SELECT count(*) AS total_rooms,
                               count(*) FILTER (WHERE closed_at IS NULL) AS open_rooms,
                               min(created_at) FILTER (WHERE closed_at IS NULL) AS oldest_opened_at
                          FROM minduel.media_room_binding
                        """));
        result.put("participants", one("""
                        SELECT count(*) AS total_bindings,
                               count(*) FILTER (WHERE revoked_at IS NULL) AS active_bindings,
                               count(*) FILTER (WHERE revoked_at IS NOT NULL) AS revoked_bindings
                          FROM minduel.media_participant_binding
                        """));
        result.put(
                "battlesByState", grouped("SELECT state AS key, count(*) AS value FROM minduel.battle GROUP BY state"));
        result.put("grantEvents", one("""
                        SELECT count(*) FILTER (WHERE event_type ILIKE '%MEDIA%GRANT%') AS issued,
                               count(*) FILTER (WHERE event_type ILIKE '%MEDIA%REVOK%') AS revoked
                          FROM minduel.outbox_event
                         WHERE created_at >= :dayAgo
                        """));
        return result;
    }

    private Map<String, Object> retentionInternal() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", clock.instant());
        result.put("assessmentResponsePurge", one("""
                        SELECT count(*) FILTER (WHERE completed_at IS NULL) AS pending,
                               count(*) FILTER (WHERE completed_at IS NULL AND purge_at <= :now) AS overdue,
                               count(*) FILTER (WHERE completed_at IS NOT NULL) AS completed,
                               min(purge_at) FILTER (WHERE completed_at IS NULL) AS next_due_at
                          FROM minduel.assessment_response_purge_job
                        """));
        result.put(
                "privacyProcessors",
                grouped("SELECT status AS key, count(*) AS value FROM minduel.processor_operation GROUP BY status"));
        result.put("privacyRequests", one("""
                        SELECT count(*) FILTER (WHERE status IN ('REQUESTED','RESTRICTED','PROCESSING')) AS pending,
                               count(*) FILTER (WHERE status IN ('REQUESTED','RESTRICTED','PROCESSING') AND due_at <= :now)
                                   AS overdue,
                               min(due_at) FILTER (WHERE status IN ('REQUESTED','RESTRICTED','PROCESSING')) AS next_due_at
                          FROM minduel.privacy_request
                        """));
        result.put("localRetention", one("""
                        SELECT max(completed_at) AS last_completed_at,
                               count(*) FILTER (WHERE completed_at >= :dayAgo) AS runs_last_day
                          FROM minduel.local_retention_run
                        """));
        result.put("notificationDispatch", one("""
                        SELECT count(*) FILTER (WHERE status='PENDING') AS pending,
                               count(*) FILTER (WHERE status='PENDING' AND next_attempt_at<=:now) AS due,
                               count(*) FILTER (WHERE status='FAILED') AS failed,
                               max(delivered_at) AS last_sent_at
                          FROM minduel.notification_delivery
                        """));
        return result;
    }

    private Map<String, Object> releaseEvidenceInternal() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(
                "byStatus",
                grouped("SELECT status AS key, count(*) AS value FROM minduel.release_evidence GROUP BY status"));
        result.put("latest", jdbc.queryForList("""
                        SELECT release_key, max(collected_at) AS latest_collected_at,
                               count(*) AS evidence_count,
                               count(*) FILTER (WHERE status='FAILED') AS failed_count
                          FROM minduel.release_evidence GROUP BY release_key
                      ORDER BY latest_collected_at DESC LIMIT 10
                        """, Map.of()));
        return result;
    }

    private Map<String, Object> one(String sql) {
        return camelize(jdbc.queryForMap(
                sql,
                Map.of(
                        "now", java.sql.Timestamp.from(clock.instant()),
                        "dayAgo", java.sql.Timestamp.from(clock.instant().minusSeconds(86_400)))));
    }

    private Map<String, Long> grouped(String sql) {
        Map<String, Long> result = new LinkedHashMap<>();
        jdbc.queryForList(sql, Map.of())
                .forEach(row -> result.put(String.valueOf(row.get("key")), ((Number) row.get("value")).longValue()));
        return result;
    }

    private static Map<String, Object> camelize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(camel(key), value));
        return result;
    }

    private static String camel(String key) {
        StringBuilder result = new StringBuilder();
        boolean upper = false;
        for (char character : key.toCharArray()) {
            if (character == '_') {
                upper = true;
            } else {
                result.append(upper ? Character.toUpperCase(character) : Character.toLowerCase(character));
                upper = false;
            }
        }
        return result.toString();
    }
}
