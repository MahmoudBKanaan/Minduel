package com.minduel.administration.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Appends complete privileged read/write evidence to the immutable audit_event relation. */
public class PrivilegedAuditService {
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Clock clock;

    public PrivilegedAuditService(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
    }

    public void read(AdminOperationContext context, String action, String objectType, UUID objectId) {
        append(context, action, objectType, objectId, "READ", null, null, null, "SUCCESS");
    }

    public void write(
            AdminOperationContext context,
            String action,
            String objectType,
            UUID objectId,
            Object before,
            Object after,
            String changeReason) {
        append(context, action, objectType, objectId, "WRITE", before, after, changeReason, "SUCCESS");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void outcome(
            AdminOperationContext context,
            String action,
            String objectType,
            UUID objectId,
            String accessType,
            String changeReason,
            String outcome) {
        append(context, action, objectType, objectId, accessType, null, null, changeReason, outcome);
    }

    private void append(
            AdminOperationContext context,
            String action,
            String objectType,
            UUID objectId,
            String accessType,
            Object before,
            Object after,
            String changeReason,
            String outcome) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("accessType", accessType);
        if (before != null) metadata.put("before", before);
        if (after != null) metadata.put("after", after);
        if (changeReason != null) metadata.put("changeReason", changeReason);
        var parameters = new MapSqlParameterSource()
                .addValue("id", UUID.randomUUID())
                .addValue("actorId", context.actor().administratorId())
                .addValue("action", action)
                .addValue("objectType", objectType)
                .addValue("objectId", objectId)
                .addValue("purpose", context.purpose())
                .addValue("outcome", outcome)
                .addValue("correlationId", context.correlationId())
                .addValue("metadata", json(metadata))
                .addValue("occurredAt", java.sql.Timestamp.from(clock.instant()));
        jdbc.queryForObject("""
                SELECT minduel.append_staff_audit_event(
                    :id, :actorId, :action, :objectType, :objectId, :purpose,
                    :outcome, :correlationId, CAST(:metadata AS jsonb), :occurredAt
                )
                """, parameters, Boolean.class);
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("audit metadata cannot be serialized", exception);
        }
    }
}
