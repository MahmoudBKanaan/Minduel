package com.minduel.administration.application.moderation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Authoritative report, case, evidence, finding, sanction, linked-case and appeal operations. */
public class AdminModerationWorkflowService {
    private static final Set<String> CASE_STATES =
            Set.of("OPEN", "TRIAGED", "IN_REVIEW", "ACTIONED", "APPEALED", "CLOSED");
    private static final Set<String> PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");
    private static final Set<String> ACTIONS =
            Set.of("INFORMATION", "WARNING", "RESTRICTION", "SUSPENSION", "PERMANENT_BAN");
    private static final Set<String> SANCTIONS = Set.of("RESTRICTION", "SUSPENSION", "PERMANENT_BAN");
    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final ObjectMapper mapper;
    private final Clock clock;

    public AdminModerationWorkflowService(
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
    public List<Map<String, Object>> reportQueue(
            AdminOperationContext context, String status, String severity, int limit) {
        authorization.require(context.actor(), AdminPermission.MODERATION_READ);
        int bounded = Math.max(1, Math.min(limit, 200));
        var parameters = new MapSqlParameterSource()
                .addValue("status", optionalUpper(status))
                .addValue("severity", optionalUpper(severity))
                .addValue("limit", bounded);
        List<Map<String, Object>> rows =
                jdbc.queryForList("""
                        SELECT r.id, r.reporter_account_id, r.target_account_id, r.battle_id,
                               r.reason_code, r.severity, r.status, r.created_at,
                               (r.note_ciphertext IS NOT NULL) AS note_present,
                               c.id AS case_id, c.state AS case_state, c.priority AS case_priority
                          FROM minduel.report r
                     LEFT JOIN minduel.moderation_case c ON c.primary_report_id=r.id
                         WHERE (CAST(:status AS varchar) IS NULL OR r.status=CAST(:status AS varchar))
                           AND (CAST(:severity AS varchar) IS NULL OR r.severity=CAST(:severity AS varchar))
                      ORDER BY CASE r.severity
                                   WHEN 'CRITICAL' THEN 1 WHEN 'HIGH' THEN 2
                                   WHEN 'MEDIUM' THEN 3 ELSE 4 END,
                               r.created_at
                         LIMIT :limit
                        """, parameters).stream().map(this::normalize).toList();
        audit.read(context, "MODERATION_REPORT_QUEUE_READ", "REPORT_QUEUE", null);
        return rows;
    }

    @Transactional
    public Map<String, Object> openCase(AdminOperationContext context, UUID reportId, String priority, String reason) {
        authorization.require(context.actor(), AdminPermission.MODERATION_INVESTIGATE);
        String normalizedPriority = allowed(priority, PRIORITIES, "priority");
        Map<String, Object> report = report(reportId);
        UUID caseId = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.update(
                """
                INSERT INTO minduel.moderation_case (
                    id, primary_report_id, assigned_to, state, priority, opened_at, due_at
                ) VALUES (:id, :reportId, :actor, 'OPEN', :priority, :now, :dueAt)
                """,
                new MapSqlParameterSource()
                        .addValue("id", caseId)
                        .addValue("reportId", reportId)
                        .addValue("actor", context.actor().administratorId())
                        .addValue("priority", normalizedPriority)
                        .addValue("now", java.sql.Timestamp.from(now))
                        .addValue("dueAt", java.sql.Timestamp.from(now.plus(sla(normalizedPriority)))));
        jdbc.update(
                "UPDATE minduel.report SET status='TRIAGED', severity=:priority WHERE id=:id AND status='SUBMITTED'",
                new MapSqlParameterSource()
                        .addValue("priority", normalizedPriority)
                        .addValue("id", reportId));
        Map<String, Object> after = caseDetailInternal(caseId);
        audit.write(
                context,
                "MODERATION_CASE_OPEN",
                "MODERATION_CASE",
                caseId,
                report,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> caseDetail(AdminOperationContext context, UUID caseId) {
        authorization.require(context.actor(), AdminPermission.MODERATION_READ);
        Map<String, Object> result = caseDetailInternal(caseId);
        audit.read(context, "MODERATION_CASE_READ", "MODERATION_CASE", caseId);
        return result;
    }

    @Transactional
    public Map<String, Object> transitionCase(
            AdminOperationContext context,
            UUID caseId,
            long expectedVersion,
            String nextState,
            String priority,
            UUID assignedTo,
            Instant dueAt,
            String reason) {
        authorization.require(context.actor(), AdminPermission.MODERATION_INVESTIGATE);
        String state = allowed(nextState, CASE_STATES, "state");
        String normalizedPriority = allowed(priority, PRIORITIES, "priority");
        Map<String, Object> before = caseDetailInternal(caseId);
        requireEligibleAssignee(assignedTo);
        Instant closedAt = "CLOSED".equals(state) ? clock.instant() : null;
        int changed = jdbc.update(
                """
                UPDATE minduel.moderation_case
                   SET state=:state, priority=:priority, assigned_to=:assignedTo,
                       due_at=COALESCE(:dueAt, due_at), closed_at=:closedAt, version=version+1
                 WHERE id=:id AND version=:expectedVersion
                """,
                new MapSqlParameterSource()
                        .addValue("state", state)
                        .addValue("priority", normalizedPriority)
                        .addValue("assignedTo", assignedTo)
                        .addValue("dueAt", dueAt == null ? null : java.sql.Timestamp.from(dueAt))
                        .addValue("closedAt", closedAt == null ? null : java.sql.Timestamp.from(closedAt))
                        .addValue("id", caseId)
                        .addValue("expectedVersion", expectedVersion));
        requireChanged(changed, "case version changed or transition was rejected");
        Map<String, Object> after = caseDetailInternal(caseId);
        audit.write(
                context,
                "MODERATION_CASE_TRANSITION",
                "MODERATION_CASE",
                caseId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> addEvidence(
            AdminOperationContext context, UUID caseId, long expectedVersion, EvidenceInput input) {
        authorization.require(context.actor(), AdminPermission.MODERATION_INVESTIGATE);
        claimCase(caseId, expectedVersion);
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.update(
                """
                INSERT INTO minduel.moderation_evidence_metadata (
                    id, case_id, evidence_type, source_object_type, source_object_id,
                    metadata, purpose, collected_by, created_at
                ) VALUES (
                    :id, :caseId, :evidenceType, :sourceType, :sourceId,
                    CAST(:metadata AS jsonb), :purpose, :actor, :now
                )
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("caseId", caseId)
                        .addValue("evidenceType", required(input.evidenceType(), 40, "evidenceType"))
                        .addValue("sourceType", required(input.sourceObjectType(), 40, "sourceObjectType"))
                        .addValue("sourceId", input.sourceObjectId())
                        .addValue("metadata", json(input.metadata() == null ? Map.of() : input.metadata()))
                        .addValue("purpose", context.purpose())
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(now)));
        Map<String, Object> after = Map.of(
                "id",
                id,
                "caseId",
                caseId,
                "evidenceType",
                input.evidenceType(),
                "sourceObjectType",
                input.sourceObjectType(),
                "createdAt",
                now);
        audit.write(
                context,
                "MODERATION_EVIDENCE_ADD",
                "MODERATION_EVIDENCE",
                id,
                null,
                after,
                required(input.changeReason(), 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> addFinding(
            AdminOperationContext context, UUID caseId, long expectedVersion, FindingInput input) {
        authorization.require(context.actor(), AdminPermission.MODERATION_INVESTIGATE);
        claimCase(caseId, expectedVersion);
        String determination = allowed(
                input.determination(), Set.of("SUBSTANTIATED", "UNSUBSTANTIATED", "INCONCLUSIVE"), "determination");
        UUID id = UUID.randomUUID();
        Instant now = clock.instant();
        jdbc.update(
                """
                INSERT INTO minduel.moderation_finding (
                    id, case_id, finding_code, determination, summary, actor_id, created_at
                ) VALUES (:id, :caseId, :code, :determination, :summary, :actor, :now)
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("caseId", caseId)
                        .addValue("code", required(input.findingCode(), 60, "findingCode"))
                        .addValue("determination", determination)
                        .addValue("summary", required(input.summary(), 1000, "summary"))
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(now)));
        Map<String, Object> after = Map.of(
                "id",
                id,
                "caseId",
                caseId,
                "findingCode",
                input.findingCode(),
                "determination",
                determination,
                "summary",
                input.summary(),
                "createdAt",
                now);
        audit.write(
                context,
                "MODERATION_FINDING_ADD",
                "MODERATION_FINDING",
                id,
                null,
                after,
                required(input.changeReason(), 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> addAction(
            AdminOperationContext context, UUID caseId, long expectedVersion, ActionInput input) {
        String type = allowed(input.actionType(), ACTIONS, "actionType");
        authorization.require(
                context.actor(),
                SANCTIONS.contains(type)
                        ? AdminPermission.MODERATION_SANCTION
                        : AdminPermission.MODERATION_INVESTIGATE);
        Map<String, Object> caseBefore = caseRow(caseId);
        if (!"IN_REVIEW".equals(caseBefore.get("state"))) {
            throw new IllegalStateException("moderation actions require a case in IN_REVIEW state");
        }
        requireChanged(
                jdbc.update(
                        "UPDATE minduel.moderation_case SET state='ACTIONED', version=version+1 "
                                + "WHERE id=:id AND state='IN_REVIEW' AND version=:expectedVersion",
                        Map.of("id", caseId, "expectedVersion", expectedVersion)),
                "case version changed or action was rejected");
        UUID targetId = jdbc.queryForObject("""
                SELECT r.target_account_id
                  FROM minduel.moderation_case c JOIN minduel.report r ON r.id=c.primary_report_id
                 WHERE c.id=:id
                """, Map.of("id", caseId), UUID.class);
        validateActionWindow(type, input.endsAt());
        UUID actionId = UUID.randomUUID();
        Instant now = clock.instant();
        Instant startsAt = input.startsAt() == null ? now : input.startsAt();
        jdbc.update(
                """
                INSERT INTO minduel.moderation_action (
                    id, case_id, target_account_id, action_type, reason_code,
                    starts_at, ends_at, actor_id, created_at
                ) VALUES (:id, :caseId, :target, :type, :reason, :startsAt, :endsAt, :actor, :now)
                """,
                new MapSqlParameterSource()
                        .addValue("id", actionId)
                        .addValue("caseId", caseId)
                        .addValue("target", targetId)
                        .addValue("type", type)
                        .addValue("reason", required(input.reasonCode(), 60, "reasonCode"))
                        .addValue("startsAt", java.sql.Timestamp.from(startsAt))
                        .addValue("endsAt", input.endsAt() == null ? null : java.sql.Timestamp.from(input.endsAt()))
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(now)));
        if (SANCTIONS.contains(type)) {
            String accountStatus =
                    switch (type) {
                        case "RESTRICTION" -> "RESTRICTED";
                        case "SUSPENSION" -> "SUSPENDED";
                        case "PERMANENT_BAN" -> "BANNED";
                        default -> throw new IllegalStateException("unsupported sanction");
                    };
            jdbc.update(
                    "UPDATE minduel.account SET status=:status, version=version+1 WHERE id=:id",
                    new MapSqlParameterSource()
                            .addValue("status", accountStatus)
                            .addValue("id", targetId));
        }
        Map<String, Object> after = Map.of(
                "id",
                actionId,
                "caseId",
                caseId,
                "targetAccountId",
                targetId,
                "actionType",
                type,
                "reasonCode",
                input.reasonCode(),
                "startsAt",
                startsAt,
                "endsAt",
                input.endsAt() == null ? "" : input.endsAt().toString(),
                "createdAt",
                now);
        audit.write(
                context,
                SANCTIONS.contains(type) ? "MODERATION_SANCTION_ISSUE" : "MODERATION_ACTION_ISSUE",
                "MODERATION_ACTION",
                actionId,
                caseBefore,
                after,
                required(input.changeReason(), 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> linkCase(
            AdminOperationContext context,
            UUID caseId,
            long expectedVersion,
            UUID linkedCaseId,
            String relation,
            String reason) {
        authorization.require(context.actor(), AdminPermission.MODERATION_INVESTIGATE);
        claimCase(caseId, expectedVersion);
        caseRow(linkedCaseId);
        Instant now = clock.instant();
        jdbc.update(
                """
                INSERT INTO minduel.moderation_case_link (
                    case_id, linked_case_id, relation, reason, linked_by, created_at
                ) VALUES (:caseId, :linkedCaseId, :relation, :reason, :actor, :now)
                """,
                new MapSqlParameterSource()
                        .addValue("caseId", caseId)
                        .addValue("linkedCaseId", linkedCaseId)
                        .addValue("relation", required(relation, 40, "relation"))
                        .addValue("reason", required(reason, 500, "changeReason"))
                        .addValue("actor", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(now)));
        Map<String, Object> after =
                Map.of("caseId", caseId, "linkedCaseId", linkedCaseId, "relation", relation, "createdAt", now);
        audit.write(context, "MODERATION_CASE_LINK", "MODERATION_CASE", caseId, null, after, reason);
        return after;
    }

    @Transactional
    public List<Map<String, Object>> appealQueue(AdminOperationContext context, String state, int limit) {
        authorization.require(context.actor(), AdminPermission.MODERATION_READ);
        List<Map<String, Object>> rows = jdbc
                .queryForList(
                        """
                        SELECT a.id, a.moderation_action_id, a.appellant_account_id, a.state, a.version,
                               a.reviewer_id, a.submitted_at, a.decided_at, a.decision, a.decision_reason,
                               m.case_id, m.action_type, m.actor_id AS original_actor_id
                          FROM minduel.appeal a
                          JOIN minduel.moderation_action m ON m.id=a.moderation_action_id
                         WHERE (CAST(:state AS varchar) IS NULL OR a.state=CAST(:state AS varchar))
                      ORDER BY a.submitted_at
                         LIMIT :limit
                        """,
                        new MapSqlParameterSource()
                                .addValue("state", optionalUpper(state))
                                .addValue("limit", Math.max(1, Math.min(limit, 200))))
                .stream()
                .map(this::normalize)
                .toList();
        audit.read(context, "MODERATION_APPEAL_QUEUE_READ", "APPEAL_QUEUE", null);
        return rows;
    }

    @Transactional
    public Map<String, Object> decideAppeal(
            AdminOperationContext context, UUID appealId, long expectedVersion, String decision, String reason) {
        authorization.require(context.actor(), AdminPermission.APPEAL_DECIDE);
        String normalized = allowed(decision, Set.of("UPHOLD", "MODIFY", "OVERTURN"), "decision");
        Map<String, Object> before = appeal(appealId);
        String state =
                switch (normalized) {
                    case "UPHOLD" -> "UPHELD";
                    case "MODIFY" -> "MODIFIED";
                    case "OVERTURN" -> "OVERTURNED";
                    default -> throw new IllegalStateException("unsupported appeal decision");
                };
        int changed = jdbc.update(
                """
                UPDATE minduel.appeal
                   SET state=:state, reviewer_id=:reviewer, decided_at=:now,
                       decision=:decision, decision_reason=:reason, version=version+1
                 WHERE id=:id AND version=:expectedVersion
                   AND state IN ('SUBMITTED','ELIGIBILITY_REVIEW','IN_REVIEW')
                """,
                new MapSqlParameterSource()
                        .addValue("state", state)
                        .addValue("reviewer", context.actor().administratorId())
                        .addValue("now", java.sql.Timestamp.from(clock.instant()))
                        .addValue("decision", normalized)
                        .addValue("reason", required(reason, 1000, "decisionReason"))
                        .addValue("id", appealId)
                        .addValue("expectedVersion", expectedVersion));
        requireChanged(changed, "appeal version changed or appeal is not eligible for decision");
        Map<String, Object> after = appeal(appealId);
        audit.write(context, "MODERATION_APPEAL_DECIDE", "APPEAL", appealId, before, after, reason);
        return after;
    }

    private void claimCase(UUID caseId, long expectedVersion) {
        requireChanged(
                jdbc.update(
                        "UPDATE minduel.moderation_case SET version=version+1 "
                                + "WHERE id=:id AND version=:expectedVersion AND state <> 'CLOSED'",
                        Map.of("id", caseId, "expectedVersion", expectedVersion)),
                "case version changed or case is closed");
    }

    private Map<String, Object> caseDetailInternal(UUID caseId) {
        Map<String, Object> result = new LinkedHashMap<>(caseRow(caseId));
        result.put("report", report((UUID) result.get("primaryReportId")));
        result.put(
                "evidence",
                list(
                        "SELECT * FROM minduel.moderation_evidence_metadata WHERE case_id=:id ORDER BY created_at",
                        caseId));
        result.put(
                "findings",
                list("SELECT * FROM minduel.moderation_finding WHERE case_id=:id ORDER BY created_at", caseId));
        result.put(
                "actions",
                list("SELECT * FROM minduel.moderation_action WHERE case_id=:id ORDER BY created_at", caseId));
        result.put(
                "linkedCases",
                list(
                        "SELECT * FROM minduel.moderation_case_link WHERE case_id=:id OR linked_case_id=:id ORDER BY created_at",
                        caseId));
        result.put(
                "appeals",
                list(
                        "SELECT a.id, a.moderation_action_id, a.appellant_account_id, a.state, a.version, a.reviewer_id, "
                                + "a.submitted_at, a.decided_at, a.decision, a.decision_reason "
                                + "FROM minduel.appeal a JOIN minduel.moderation_action m ON m.id=a.moderation_action_id "
                                + "WHERE m.case_id=:id ORDER BY a.submitted_at",
                        caseId));
        return result;
    }

    private Map<String, Object> caseRow(UUID id) {
        return one("SELECT * FROM minduel.moderation_case WHERE id=:id", id, "moderation case not found");
    }

    private void requireEligibleAssignee(UUID assignedTo) {
        if (assignedTo == null) return;
        Integer eligible = jdbc.queryForObject("""
                SELECT count(*)
                  FROM minduel.local_admin_identity i
                  JOIN minduel.local_admin_role r ON r.admin_identity_id=i.id
                 WHERE i.id=:id AND i.active
                   AND r.role IN ('MODERATOR','TRUST_SAFETY_LEAD')
                """, Map.of("id", assignedTo), Integer.class);
        if (eligible == null || eligible == 0) {
            throw new IllegalArgumentException("case assignee must be an active moderation administrator");
        }
    }

    private Map<String, Object> report(UUID id) {
        return one(
                "SELECT id, reporter_account_id, target_account_id, battle_id, reason_code, severity, status, "
                        + "created_at, (note_ciphertext IS NOT NULL) AS note_present FROM minduel.report WHERE id=:id",
                id,
                "report not found");
    }

    private Map<String, Object> appeal(UUID id) {
        return one(
                "SELECT id, moderation_action_id, appellant_account_id, state, version, reviewer_id, submitted_at, "
                        + "decided_at, decision, decision_reason FROM minduel.appeal WHERE id=:id",
                id,
                "appeal not found");
    }

    private Map<String, Object> one(String sql, UUID id, String message) {
        try {
            return normalize(jdbc.queryForMap(sql, Map.of("id", id)));
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException(message);
        }
    }

    private List<Map<String, Object>> list(String sql, UUID id) {
        return jdbc.queryForList(sql, Map.of("id", id)).stream()
                .map(this::normalize)
                .toList();
    }

    private Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(camel(key), normalizeValue(value)));
        return result;
    }

    private Object normalizeValue(Object value) {
        if (value != null
                && "org.postgresql.util.PGobject".equals(value.getClass().getName())) {
            try {
                return mapper.readValue(value.toString(), Object.class);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("stored moderation metadata is invalid", exception);
            }
        }
        return value;
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("evidence metadata is not serializable", exception);
        }
    }

    private static String camel(String value) {
        StringBuilder result = new StringBuilder();
        boolean upper = false;
        for (char character : value.toCharArray()) {
            if (character == '_') upper = true;
            else {
                result.append(upper ? Character.toUpperCase(character) : character);
                upper = false;
            }
        }
        return result.toString();
    }

    private static Duration sla(String priority) {
        return switch (priority) {
            case "CRITICAL" -> Duration.ofMinutes(15);
            case "HIGH" -> Duration.ofHours(2);
            case "MEDIUM" -> Duration.ofHours(24);
            default -> Duration.ofHours(72);
        };
    }

    private static void validateActionWindow(String type, Instant endsAt) {
        if (Set.of("RESTRICTION", "SUSPENSION").contains(type) && endsAt == null) {
            throw new IllegalArgumentException(type + " requires endsAt");
        }
        if ("PERMANENT_BAN".equals(type) && endsAt != null) {
            throw new IllegalArgumentException("PERMANENT_BAN forbids endsAt");
        }
    }

    private static String optionalUpper(String value) {
        return value == null || value.isBlank() ? null : value.strip().toUpperCase(Locale.ROOT);
    }

    private static String allowed(String value, Set<String> allowed, String name) {
        String normalized = required(value, 60, name).toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) throw new IllegalArgumentException("unsupported " + name);
        return normalized;
    }

    private static String required(String value, int maximum, String name) {
        String normalized = Objects.requireNonNull(value, name).strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw new IllegalArgumentException(name + " has an invalid length");
        }
        return normalized;
    }

    private static void requireChanged(int changed, String message) {
        if (changed != 1) throw new IllegalStateException(message);
    }

    public record EvidenceInput(
            String evidenceType,
            String sourceObjectType,
            UUID sourceObjectId,
            Map<String, Object> metadata,
            String changeReason) {}

    public record FindingInput(String findingCode, String determination, String summary, String changeReason) {}

    public record ActionInput(
            String actionType, String reasonCode, Instant startsAt, Instant endsAt, String changeReason) {}
}
