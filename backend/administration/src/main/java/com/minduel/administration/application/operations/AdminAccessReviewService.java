package com.minduel.administration.application.operations;

import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Immutable access-review decisions backed by the governed audit trail. */
public class AdminAccessReviewService {
    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final Clock clock;

    public AdminAccessReviewService(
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
    public List<Map<String, Object>> list(AdminOperationContext context, int limit) {
        authorization.require(context.actor(), AdminPermission.AUDIT_READ);
        List<Map<String, Object>> result =
                jdbc.queryForList("""
                SELECT id, actor_id AS reviewer_id, object_id AS review_id,
                       purpose, outcome, metadata, occurred_at
                  FROM minduel.admin_audit_event
                 WHERE action='ACCESS_REVIEW_DECISION'
              ORDER BY occurred_at DESC, id DESC LIMIT :limit
                """, Map.of("limit", Math.max(1, Math.min(limit, 200)))).stream()
                        .map(AdminAccessReviewService::camelize)
                        .toList();
        audit.read(context, "ACCESS_REVIEW_LIST", "ACCESS_REVIEW", null);
        return result;
    }

    @Transactional
    public Map<String, Object> record(AdminOperationContext context, Map<String, Object> command) {
        authorization.require(context.actor(), AdminPermission.ACCESS_REVIEW_WRITE);
        Map<String, Object> safeCommand = command == null ? Map.of() : Map.copyOf(command);
        String reason = required(safeCommand.get("changeReason"), "changeReason");
        UUID operationId = UUID.randomUUID();
        audit.write(context, "ACCESS_REVIEW_DECISION", "ACCESS_REVIEW", operationId, null, safeCommand, reason);
        return Map.of("operationId", operationId, "acceptedAt", clock.instant());
    }

    private static String required(Object value, String name) {
        String text = value == null ? "" : value.toString().strip();
        if (text.isEmpty() || text.length() > 1000) {
            throw new IllegalArgumentException(name + " must contain 1..1000 characters");
        }
        return text;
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
            if (character == '_') upper = true;
            else {
                result.append(upper ? Character.toUpperCase(character) : Character.toLowerCase(character));
                upper = false;
            }
        }
        return result.toString();
    }
}
