package com.minduel.administration.application.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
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

/** Purpose-bound immutable audit search and spreadsheet-safe CSV export. */
public class AdminAuditWorkflowService {
    private static final Duration MAXIMUM_RANGE = Duration.ofDays(31);
    private static final Set<String> OUTCOMES = Set.of("SUCCESS", "FAILURE", "DENIED", "PARTIAL");
    private static final Set<String> ACTOR_TYPES = Set.of("PARTICIPANT", "STAFF", "SYSTEM", "PROCESSOR", "ANONYMOUS");
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss", Locale.ROOT).withZone(ZoneOffset.UTC);

    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final ObjectMapper mapper;

    public AdminAuditWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional
    public List<Map<String, Object>> search(AdminOperationContext context, AuditQuery query, int limit) {
        authorization.require(context.actor(), AdminPermission.AUDIT_READ);
        validate(query);
        List<Map<String, Object>> rows = query(query, Math.max(1, Math.min(limit, 500)));
        audit.read(context, "AUDIT_EVENT_SEARCH", "AUDIT_EVENT", null);
        return rows;
    }

    @Transactional
    public ExportArtifact export(AdminOperationContext context, AuditQuery query) {
        authorization.require(context.actor(), AdminPermission.AUDIT_READ);
        validate(query);
        List<Map<String, Object>> rows = query(query, 10_000);
        StringBuilder csv = new StringBuilder();
        csv.append(
                "id,occurredAt,actorType,actorId,action,objectType,objectId,purpose,outcome,correlationId,metadata\r\n");
        for (Map<String, Object> row : rows) {
            appendRow(
                    csv,
                    row.get("id"),
                    row.get("occurredAt"),
                    row.get("actorType"),
                    row.get("actorId"),
                    row.get("action"),
                    row.get("objectType"),
                    row.get("objectId"),
                    row.get("purpose"),
                    row.get("outcome"),
                    row.get("correlationId"),
                    json(row.get("metadata")));
        }
        audit.read(context, "AUDIT_EVENT_EXPORT", "AUDIT_EVENT_EXPORT", null);
        byte[] body = ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
        return new ExportArtifact(body, "minduel-audit-" + FILE_TIME.format(query.to()) + ".csv", rows.size());
    }

    @Transactional
    public Map<String, Object> detail(AdminOperationContext context, UUID eventId) {
        authorization.require(context.actor(), AdminPermission.AUDIT_READ);
        try {
            Map<String, Object> result = normalize(jdbc.queryForMap("""
                    SELECT id, actor_type, actor_id, action, object_type, object_id,
                           purpose, outcome, correlation_id, metadata, occurred_at
                      FROM minduel.admin_audit_event WHERE id=:id
                  ORDER BY occurred_at DESC LIMIT 1
                    """, Map.of("id", eventId)));
            audit.read(context, "AUDIT_EVENT_READ", "AUDIT_EVENT", eventId);
            return result;
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("audit event not found");
        }
    }

    private List<Map<String, Object>> query(AuditQuery query, int limit) {
        var parameters = new MapSqlParameterSource()
                .addValue("from", java.sql.Timestamp.from(query.from()))
                .addValue("to", java.sql.Timestamp.from(query.to()))
                .addValue("actorType", optionalAllowed(query.actorType(), ACTOR_TYPES, "actorType"))
                .addValue("actorId", query.actorId())
                .addValue("action", nullable(query.action(), 100, "action"))
                .addValue("objectType", nullable(query.objectType(), 80, "objectType"))
                .addValue("objectId", query.objectId())
                .addValue("outcome", optionalAllowed(query.outcome(), OUTCOMES, "outcome"))
                .addValue("correlationId", query.correlationId())
                .addValue("limit", limit);
        return jdbc.queryForList("""
                        SELECT id, actor_type, actor_id, action, object_type, object_id,
                               purpose, outcome, correlation_id, metadata, occurred_at
                          FROM minduel.admin_audit_event
                         WHERE occurred_at >= :from AND occurred_at < :to
                           AND (CAST(:actorType AS varchar) IS NULL
                                OR actor_type=CAST(:actorType AS varchar))
                           AND (CAST(:actorId AS uuid) IS NULL OR actor_id=CAST(:actorId AS uuid))
                           AND (CAST(:action AS varchar) IS NULL OR action=CAST(:action AS varchar))
                           AND (CAST(:objectType AS varchar) IS NULL
                                OR object_type=CAST(:objectType AS varchar))
                           AND (CAST(:objectId AS uuid) IS NULL OR object_id=CAST(:objectId AS uuid))
                           AND (CAST(:outcome AS varchar) IS NULL OR outcome=CAST(:outcome AS varchar))
                           AND (CAST(:correlationId AS uuid) IS NULL
                                OR correlation_id=CAST(:correlationId AS uuid))
                      ORDER BY occurred_at DESC, id DESC LIMIT :limit
                        """, parameters).stream().map(this::normalize).toList();
    }

    private Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(camel(key), "metadata".equals(key) ? parseJson(value) : value));
        return result;
    }

    private Object parseJson(Object value) {
        if (value == null) return Map.of();
        try {
            return mapper.convertValue(mapper.readTree(value.toString()), Object.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("stored audit metadata is invalid", exception);
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("audit metadata cannot be exported", exception);
        }
    }

    private static void validate(AuditQuery query) {
        if (query == null || query.from() == null || query.to() == null) {
            throw new IllegalArgumentException("from and to are required");
        }
        Duration range = Duration.between(query.from(), query.to());
        if (range.isNegative() || range.isZero() || range.compareTo(MAXIMUM_RANGE) > 0) {
            throw new IllegalArgumentException("audit search range must be between 1 second and 31 days");
        }
    }

    private static void appendRow(StringBuilder csv, Object... values) {
        for (int index = 0; index < values.length; index++) {
            if (index > 0) csv.append(',');
            csv.append(safeCsvCell(values[index]));
        }
        csv.append("\r\n");
    }

    static String safeCsvCell(Object value) {
        String text = value == null ? "" : value.toString();
        String stripped = text.stripLeading();
        boolean controlPrefix = !text.isEmpty() && "\t\r".indexOf(text.charAt(0)) >= 0;
        boolean formulaPrefix = !stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0;
        if (controlPrefix || formulaPrefix) {
            text = "'" + text;
        }
        return '"' + text.replace("\"", "\"\"") + '"';
    }

    private static String optionalAllowed(String value, Set<String> allowed, String name) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.strip().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) throw new IllegalArgumentException(name + " is unsupported");
        return normalized;
    }

    private static String nullable(String value, int maximum, String name) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.strip();
        if (normalized.length() > maximum) throw new IllegalArgumentException(name + " is too long");
        return normalized;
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

    public record AuditQuery(
            Instant from,
            Instant to,
            String actorType,
            UUID actorId,
            String action,
            String objectType,
            UUID objectId,
            String outcome,
            UUID correlationId) {}

    public record ExportArtifact(byte[] body, String filename, int rowCount) {}
}
