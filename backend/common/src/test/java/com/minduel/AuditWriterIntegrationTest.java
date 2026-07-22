package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.audit.AuditEvent;
import com.minduel.common.audit.AuditEventStore;
import com.minduel.common.audit.AuditWriter;
import com.minduel.common.id.UuidV7;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/**
 * Integration-style audit writer tests: caller-transaction rollback, append-only immutability and
 * required field enforcement.
 */
class AuditWriterIntegrationTest {

    @Test
    void transactionRollbackDropsBufferedAuditRows() {
        TxAuditStore store = new TxAuditStore();
        Instant now = Instant.parse("2026-07-19T20:00:00Z");
        AuditWriter writer = new AuditWriter(store, FixedTimeProvider.at(now));
        UUID correlation = UuidV7.newId();
        UUID actor = UuidV7.newId();

        store.begin();
        writer.privilegedWrite(
                correlation, actor, "account", actor.toString(), Map.of("outcome", "success"));
        writer.configChange(correlation, actor, "matchmaking.limits", "3", Map.of("outcome", "staged"));
        assertEquals(2, store.buffer.size());
        assertTrue(store.committed.isEmpty());

        store.rollback();
        assertTrue(store.buffer.isEmpty());
        assertTrue(store.committed.isEmpty());

        // Later successful transaction still works.
        store.begin();
        writer.privilegedRead(
                correlation, actor, "account", actor.toString(), Map.of("outcome", "success"));
        store.commit();
        assertEquals(1, store.committed.size());
        assertEquals(AuditWriter.ACTION_PRIVILEGED_READ, store.committed.getFirst().action());
    }

    @Test
    void committedRowsAreImmutableAndAppendOnly() {
        TxAuditStore store = new TxAuditStore();
        AuditWriter writer = new AuditWriter(store, FixedTimeProvider.atEpochMilli(1_000));
        store.begin();
        AuditEvent first = writer.privilegedWrite(
                UuidV7.newId(),
                UuidV7.newId(),
                "battle",
                UuidV7.newId().toString(),
                Map.of("outcome", "success"));
        store.commit();

        assertThrows(UnsupportedOperationException.class, () -> first.attributes().put("x", "y"));
        assertThrows(UnsupportedOperationException.class, () -> store.committed.clear());
        assertThrows(UnsupportedOperationException.class, () -> store.committed.add(first));

        store.begin();
        AuditEvent second = writer.ruleChange(
                UuidV7.newId(), UuidV7.newId(), "BR-054", Map.of("outcome", "updated"));
        store.commit();

        assertEquals(2, store.committed.size());
        assertEquals(first.id(), store.committed.get(0).id());
        assertEquals(second.id(), store.committed.get(1).id());
        assertNotNull(first.occurredAt());
        assertNotNull(first.correlationId());
        assertNotNull(first.action());
        assertNotNull(first.resourceType());
    }

    @Test
    void requiredFieldsAreEnforced() {
        Instant now = Instant.parse("2026-07-19T21:00:00Z");
        assertThrows(
                NullPointerException.class,
                () -> new AuditEvent(
                        null,
                        now,
                        UuidV7.newId(),
                        UuidV7.newId(),
                        AuditWriter.ACTION_PRIVILEGED_READ,
                        "account",
                        "id",
                        Map.of()));
        assertThrows(
                NullPointerException.class,
                () -> new AuditEvent(
                        UuidV7.newId(),
                        now,
                        null,
                        UuidV7.newId(),
                        AuditWriter.ACTION_PRIVILEGED_READ,
                        "account",
                        "id",
                        Map.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AuditEvent(
                        UuidV7.newId(),
                        now,
                        UuidV7.newId(),
                        UuidV7.newId(),
                        "",
                        "account",
                        "id",
                        Map.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AuditEvent(
                        UuidV7.newId(),
                        now,
                        UuidV7.newId(),
                        UuidV7.newId(),
                        AuditWriter.ACTION_PRIVILEGED_READ,
                        "",
                        "id",
                        Map.of()));

        AuditEvent ok = AuditEvent.privileged(
                now,
                UuidV7.newId(),
                null,
                AuditWriter.ACTION_CONFIG_CHANGE,
                "runtime_configuration",
                "feature.flags",
                Map.of("outcome", "ok", "password", "nope"));
        assertTrue(ok.attributes().containsKey("outcome"));
        assertFalse(ok.attributes().containsKey("password"));
    }

    @Test
    void writerRequiresStoreParticipationInSameUnitOfWork() {
        TxAuditStore store = new TxAuditStore();
        AuditWriter writer = new AuditWriter(store, FixedTimeProvider.atEpochMilli(0));
        // Without begin(), store auto-commits for convenience — still appends one immutable row.
        writer.privilegedRead(UuidV7.newId(), UuidV7.newId(), "account", "a1", Map.of("outcome", "ok"));
        assertEquals(1, store.committed.size());
        assertThrows(NullPointerException.class, () -> writer.write(null));
    }

    /** Transactional append-only store: buffer until commit; committed list is unmodifiable. */
    static final class TxAuditStore implements AuditEventStore {
        final List<AuditEvent> buffer = new ArrayList<>();
        List<AuditEvent> committed = List.of();
        private final List<AuditEvent> durable = new CopyOnWriteArrayList<>();
        private boolean inTx;

        void begin() {
            inTx = true;
            buffer.clear();
        }

        void commit() {
            if (!inTx) {
                throw new IllegalStateException("no transaction");
            }
            durable.addAll(buffer);
            buffer.clear();
            committed = Collections.unmodifiableList(new ArrayList<>(durable));
            inTx = false;
        }

        void rollback() {
            buffer.clear();
            inTx = false;
            committed = Collections.unmodifiableList(new ArrayList<>(durable));
        }

        @Override
        public void append(AuditEvent event) {
            if (!inTx) {
                durable.add(event);
                committed = Collections.unmodifiableList(new ArrayList<>(durable));
                return;
            }
            buffer.add(event);
        }
    }
}
