package com.minduel.administration.application.support;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Purpose-limited support projections; deliberately excludes vectors and moderation evidence/details. */
public class AdminSupportWorkflowService {
    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final Clock clock;

    public AdminSupportWorkflowService(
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
    public Map<String, Object> account(AdminOperationContext context, UUID accountId) {
        authorization.require(context.actor(), AdminPermission.SUPPORT_READ);
        Map<String, Object> view = one(
                """
                SELECT a.id, a.status, a.created_at, a.updated_at, a.deletion_requested_at, a.deleted_at,
                       count(DISTINCT d.id) AS device_count,
                       count(DISTINCT s.id) FILTER (WHERE s.revoked_at IS NULL AND s.expires_at > :now) AS active_session_count,
                       count(DISTINCT p.id) FILTER (WHERE p.status IN ('REQUESTED','RESTRICTED','PROCESSING','READY'))
                           AS active_privacy_request_count
                  FROM minduel.account a
             LEFT JOIN minduel.device d ON d.account_id=a.id
             LEFT JOIN minduel.session s ON s.account_id=a.id
             LEFT JOIN minduel.privacy_request p ON p.account_id=a.id
                 WHERE a.id=:id GROUP BY a.id
                """,
                new MapSqlParameterSource()
                        .addValue("id", accountId)
                        .addValue("now", java.sql.Timestamp.from(clock.instant())));
        audit.read(context, "SUPPORT_ACCOUNT_READ", "ACCOUNT", accountId);
        return view;
    }

    @Transactional
    public List<Map<String, Object>> sessions(AdminOperationContext context, UUID accountId) {
        authorization.require(context.actor(), AdminPermission.SUPPORT_READ);
        ensureAccount(accountId);
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT s.id, s.device_id, s.issued_at, s.expires_at, s.rotated_at, s.revoked_at,
                       (s.reuse_detected_at IS NOT NULL) AS reuse_detected,
                       d.display_name AS device_display_name, d.platform, d.app_version,
                       d.risk_state, d.last_seen_at, d.revoked_at AS device_revoked_at
                  FROM minduel.session s JOIN minduel.device d ON d.id=s.device_id
                 WHERE s.account_id=:id ORDER BY s.issued_at DESC
                """, Map.of("id", accountId)).stream()
                .map(AdminSupportWorkflowService::camelize)
                .toList();
        audit.read(context, "SUPPORT_SESSION_READ", "ACCOUNT", accountId);
        return rows;
    }

    @Transactional
    public Map<String, Object> technical(AdminOperationContext context, UUID accountId) {
        authorization.require(context.actor(), AdminPermission.SUPPORT_READ);
        ensureAccount(accountId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("accountId", accountId);
        result.put(
                "devices",
                jdbc.queryForList("""
                SELECT id, display_name, platform, app_version, risk_state, created_at, last_seen_at, revoked_at
                  FROM minduel.device WHERE account_id=:id ORDER BY last_seen_at DESC
                """, Map.of("id", accountId)).stream()
                        .map(AdminSupportWorkflowService::camelize)
                        .toList());
        result.put(
                "authentication",
                one(
                        """
                SELECT count(*) AS session_count,
                       count(*) FILTER (WHERE revoked_at IS NULL AND expires_at > :now) AS active_session_count,
                       count(*) FILTER (WHERE reuse_detected_at IS NOT NULL) AS reuse_detection_count,
                       max(issued_at) AS latest_session_issued_at
                  FROM minduel.session WHERE account_id=:id
                """,
                        new MapSqlParameterSource()
                                .addValue("id", accountId)
                                .addValue("now", java.sql.Timestamp.from(clock.instant()))));
        result.put(
                "privacy",
                jdbc.queryForList("""
                SELECT type, status, requested_at, due_at, completed_at
                  FROM minduel.privacy_request WHERE account_id=:id ORDER BY requested_at DESC LIMIT 20
                """, Map.of("id", accountId)).stream()
                        .map(AdminSupportWorkflowService::camelize)
                        .toList());
        audit.read(context, "SUPPORT_TECHNICAL_READ", "ACCOUNT", accountId);
        return result;
    }

    @Transactional
    public Map<String, Object> revokeSessions(AdminOperationContext context, UUID accountId, String reason) {
        authorization.require(context.actor(), AdminPermission.SUPPORT_WRITE);
        ensureAccount(accountId);
        List<UUID> active = jdbc.queryForList("""
                SELECT id FROM minduel.session WHERE account_id=:id AND revoked_at IS NULL
                """, Map.of("id", accountId), UUID.class);
        int revoked = jdbc.update(
                """
                UPDATE minduel.session SET revoked_at=:now WHERE account_id=:id AND revoked_at IS NULL
                """,
                new MapSqlParameterSource()
                        .addValue("now", java.sql.Timestamp.from(clock.instant()))
                        .addValue("id", accountId));
        Map<String, Object> after = Map.of("accountId", accountId, "revokedSessionCount", revoked);
        audit.write(
                context,
                "SUPPORT_SESSION_REVOKE",
                "ACCOUNT",
                accountId,
                Map.of("activeSessionIds", active),
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    private void ensureAccount(UUID id) {
        Integer found = jdbc.queryForObject(
                "SELECT count(*) FROM minduel.account WHERE id=:id", Map.of("id", id), Integer.class);
        if (found == null || found == 0) throw new IllegalArgumentException("account not found");
    }

    private Map<String, Object> one(String sql, org.springframework.jdbc.core.namedparam.SqlParameterSource params) {
        try {
            return camelize(jdbc.queryForMap(sql, params));
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("account not found");
        }
    }

    private static Map<String, Object> camelize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> {
            StringBuilder camel = new StringBuilder();
            boolean upper = false;
            for (char c : key.toCharArray()) {
                if (c == '_') upper = true;
                else {
                    camel.append(upper ? Character.toUpperCase(c) : Character.toLowerCase(c));
                    upper = false;
                }
            }
            result.put(camel.toString(), value);
        });
        return result;
    }

    private static String required(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.strip().length() > maximum)
            throw new IllegalArgumentException(name + " must contain 1.." + maximum + " characters");
        return value.strip();
    }
}
