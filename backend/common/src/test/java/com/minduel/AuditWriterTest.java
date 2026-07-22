package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.audit.AuditEvent;
import com.minduel.common.audit.AuditEventStore;
import com.minduel.common.audit.AuditWriter;
import com.minduel.common.id.UuidV7;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

class AuditWriterTest {

    @Test
    void appendsPrivilegedReadWriteInCallerTransaction() {
        Instant now = Instant.parse("2026-07-19T16:00:00Z");
        TransactionalAuditStore store = new TransactionalAuditStore();
        AuditWriter writer = new AuditWriter(store, FixedTimeProvider.at(now));
        UUID correlation = UuidV7.newId();
        UUID actor = UuidV7.newId();

        store.begin();
        AuditEvent read = writer.privilegedRead(
                correlation, actor, "account", actor.toString(), Map.of("outcome", "success"));
        AuditEvent write = writer.privilegedWrite(
                correlation,
                actor,
                "account",
                actor.toString(),
                Map.of("action", "update", "outcome", "success"));
        assertEquals(2, store.buffer.size());
        store.commit();

        assertEquals(2, store.committed.size());
        assertEquals(AuditWriter.ACTION_PRIVILEGED_READ, read.action());
        assertEquals(AuditWriter.ACTION_PRIVILEGED_WRITE, write.action());
        assertEquals(now, read.occurredAt());
        assertEquals(correlation, write.correlationId());
    }

    @Test
    void materialConfigAndRuleChangesAreAudited() {
        Instant now = Instant.parse("2026-07-19T17:00:00Z");
        TransactionalAuditStore store = new TransactionalAuditStore();
        AuditWriter writer = new AuditWriter(store, FixedTimeProvider.at(now));
        UUID correlation = UuidV7.newId();
        UUID actor = UuidV7.newId();

        store.begin();
        AuditEvent config = writer.configChange(
                correlation, actor, "matchmaking.limits", "2", Map.of("outcome", "applied"));
        AuditEvent rule = writer.ruleChange(
                correlation, actor, "BR-054", Map.of("outcome", "updated", "reasonCode", "ops"));
        store.commit();

        assertEquals(AuditWriter.ACTION_CONFIG_CHANGE, config.action());
        assertEquals("matchmaking.limits", config.resourceId());
        assertEquals("2", config.attributes().get("configVersion"));
        assertEquals(AuditWriter.ACTION_RULE_CHANGE, rule.action());
        assertEquals("BR-054", rule.attributes().get("ruleId"));
    }

    @Test
    void rollbackDropsUncommittedAuditRowsWithCallerTransaction() {
        TransactionalAuditStore store = new TransactionalAuditStore();
        AuditWriter writer = new AuditWriter(store, FixedTimeProvider.atEpochMilli(0));
        store.begin();
        writer.privilegedWrite(
                UuidV7.newId(), UuidV7.newId(), "battle", "id-1", Map.of("outcome", "success"));
        assertEquals(1, store.buffer.size());
        store.rollback();
        assertTrue(store.committed.isEmpty());
        assertTrue(store.buffer.isEmpty());
    }

    @Test
    void rejectsUnsafeAttributeValues() {
        Instant now = Instant.parse("2026-07-19T18:00:00Z");
        AuditEvent event = AuditEvent.privileged(
                now,
                UuidV7.newId(),
                UuidV7.newId(),
                AuditWriter.ACTION_PRIVILEGED_READ,
                "account",
                "id",
                Map.of("outcome", "ok", "password", "secret", "token", "x", "email", "a@b.co"));
        assertTrue(event.attributes().containsKey("outcome"));
        assertFalse(event.attributes().containsKey("password"));
        assertFalse(event.attributes().containsKey("token"));
    }

    @Test
    void storeMustBeInvokedForWrite() {
        AtomicBoolean called = new AtomicBoolean();
        AuditEventStore store = event -> called.set(true);
        AuditWriter writer = new AuditWriter(store, FixedTimeProvider.atEpochMilli(1));
        writer.privilegedRead(UuidV7.newId(), null, "config", "k", Map.of("outcome", "ok"));
        assertTrue(called.get());
        assertThrows(NullPointerException.class, () -> writer.write(null));
    }

    /**
     * Simulates a transactional audit store: rows append to a buffer and only become durable on
     * commit — matching "append in the caller transaction".
     */
    static final class TransactionalAuditStore implements AuditEventStore {
        final List<AuditEvent> buffer = new ArrayList<>();
        final List<AuditEvent> committed = new ArrayList<>();
        private boolean inTx;

        void begin() {
            inTx = true;
            buffer.clear();
        }

        void commit() {
            if (!inTx) {
                throw new IllegalStateException("no transaction");
            }
            committed.addAll(buffer);
            buffer.clear();
            inTx = false;
        }

        void rollback() {
            buffer.clear();
            inTx = false;
        }

        @Override
        public void append(AuditEvent event) {
            if (!inTx) {
                // Auto-commit path for simple unit tests.
                committed.add(event);
                return;
            }
            buffer.add(event);
        }
    }
}
