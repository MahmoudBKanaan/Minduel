package com.minduel.common.audit;

import com.minduel.common.time.TimeProvider;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Appends audit events in the caller's transaction for privileged reads/writes and material
 * rule/config changes (KB ops / security audit requirements).
 *
 * <p>Call {@link #write} inside the same unit of work as the privileged operation so rollback removes
 * both the mutation and the audit row.
 */
public final class AuditWriter {
    public static final String ACTION_PRIVILEGED_READ = "privileged.read";
    public static final String ACTION_PRIVILEGED_WRITE = "privileged.write";
    public static final String ACTION_CONFIG_CHANGE = "config.change";
    public static final String ACTION_RULE_CHANGE = "rule.change";

    private final AuditEventStore store;
    private final TimeProvider timeProvider;

    public AuditWriter(AuditEventStore store, TimeProvider timeProvider) {
        this.store = Objects.requireNonNull(store, "store");
        this.timeProvider = Objects.requireNonNull(timeProvider, "timeProvider");
    }

    public AuditEvent write(AuditEvent event) {
        Objects.requireNonNull(event, "event");
        store.append(event);
        return event;
    }

    public AuditEvent privilegedRead(
            UUID correlationId,
            UUID actorAccountId,
            String resourceType,
            String resourceId,
            Map<String, String> attributes) {
        return write(
                AuditEvent.privileged(
                        timeProvider.now(),
                        correlationId,
                        actorAccountId,
                        ACTION_PRIVILEGED_READ,
                        resourceType,
                        resourceId,
                        attributes));
    }

    public AuditEvent privilegedWrite(
            UUID correlationId,
            UUID actorAccountId,
            String resourceType,
            String resourceId,
            Map<String, String> attributes) {
        return write(
                AuditEvent.privileged(
                        timeProvider.now(),
                        correlationId,
                        actorAccountId,
                        ACTION_PRIVILEGED_WRITE,
                        resourceType,
                        resourceId,
                        attributes));
    }

    public AuditEvent configChange(
            UUID correlationId,
            UUID actorAccountId,
            String configKey,
            String configVersion,
            Map<String, String> attributes) {
        java.util.LinkedHashMap<String, String> attrs = new java.util.LinkedHashMap<>();
        if (attributes != null) {
            attrs.putAll(attributes);
        }
        attrs.put("configKey", configKey);
        if (configVersion != null) {
            attrs.put("configVersion", configVersion);
        }
        return write(
                AuditEvent.privileged(
                        timeProvider.now(),
                        correlationId,
                        actorAccountId,
                        ACTION_CONFIG_CHANGE,
                        "runtime_configuration",
                        configKey,
                        attrs));
    }

    public AuditEvent ruleChange(
            UUID correlationId,
            UUID actorAccountId,
            String ruleId,
            Map<String, String> attributes) {
        java.util.LinkedHashMap<String, String> attrs = new java.util.LinkedHashMap<>();
        if (attributes != null) {
            attrs.putAll(attributes);
        }
        attrs.put("ruleId", ruleId);
        return write(
                AuditEvent.privileged(
                        timeProvider.now(),
                        correlationId,
                        actorAccountId,
                        ACTION_RULE_CHANGE,
                        "rule",
                        ruleId,
                        attrs));
    }

    /** Records an audit event at an explicit time (tests / backfill under controlled conditions). */
    public AuditEvent writeAt(Instant occurredAt, AuditEvent template) {
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(template, "template");
        AuditEvent event = new AuditEvent(
                template.id(),
                occurredAt,
                template.correlationId(),
                template.actorAccountId(),
                template.action(),
                template.resourceType(),
                template.resourceId(),
                template.attributes());
        return write(event);
    }
}
