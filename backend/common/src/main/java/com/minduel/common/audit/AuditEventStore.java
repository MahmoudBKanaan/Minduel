package com.minduel.common.audit;

/**
 * Append-only audit persistence port. Implementations must participate in the caller's transaction
 * (JDBC/JPA same connection; no autonomous commit).
 */
public interface AuditEventStore {
    void append(AuditEvent event);
}
