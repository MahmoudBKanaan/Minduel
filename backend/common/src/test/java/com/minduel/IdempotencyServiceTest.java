package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.error.DomainException;
import com.minduel.common.error.ErrorCode;
import com.minduel.common.idempotency.IdempotencyService;
import com.minduel.common.idempotency.IdempotencyService.SafeResponse;
import com.minduel.common.idempotency.IdempotencyStore;
import com.minduel.common.id.UuidV7;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class IdempotencyServiceTest {

    @Test
    void sameKeySameRequestReplaysOriginalResponse() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        IdempotencyService service = new IdempotencyService(store);
        UUID accountId = UuidV7.newId();
        byte[] body = "{\"score\":7}".getBytes(StandardCharsets.UTF_8);
        AtomicInteger executions = new AtomicInteger();

        SafeResponse first = service.execute(
                accountId,
                "SubmitPeerScore",
                "client-key-1",
                body,
                () -> {
                    executions.incrementAndGet();
                    return new SafeResponse(200, "resp:ref-1");
                });
        SafeResponse second = service.execute(
                accountId,
                "SubmitPeerScore",
                "client-key-1",
                body,
                () -> {
                    executions.incrementAndGet();
                    return new SafeResponse(200, "resp:ref-should-not-run");
                });

        assertEquals(1, executions.get());
        assertEquals(first, second);
        assertEquals("resp:ref-1", second.responsePayloadReference());
    }

    @Test
    void sameKeyDifferentRequestIsConflict() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        IdempotencyService service = new IdempotencyService(store);
        UUID accountId = UuidV7.newId();

        service.execute(
                accountId,
                "SubmitPeerScore",
                "client-key-2",
                "{\"score\":1}".getBytes(StandardCharsets.UTF_8),
                () -> new SafeResponse(200, "resp:a"));

        DomainException ex = assertThrows(
                DomainException.class,
                () -> service.execute(
                        accountId,
                        "SubmitPeerScore",
                        "client-key-2",
                        "{\"score\":9}".getBytes(StandardCharsets.UTF_8),
                        () -> new SafeResponse(200, "resp:b")));
        assertEquals(ErrorCode.VALIDATION_FAILED, ex.errorCode());
    }

    @Test
    void raceOnSameKeyExecutesAtMostOnce() throws Exception {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        IdempotencyService service = new IdempotencyService(store);
        UUID accountId = UuidV7.newId();
        byte[] body = "{\"score\":3}".getBytes(StandardCharsets.UTF_8);
        AtomicInteger executions = new AtomicInteger();
        CountDownLatch gate = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            tasks.add(() -> {
                gate.await(5, TimeUnit.SECONDS);
                try {
                    return service.execute(
                            accountId,
                            "SubmitPeerScore",
                            "race-key",
                            body,
                            () -> {
                                executions.incrementAndGet();
                                Thread.sleep(30);
                                return new SafeResponse(200, "resp:race");
                            });
                } catch (DomainException ex) {
                    return ex.errorCode();
                }
            });
        }

        List<Future<Object>> futures = new ArrayList<>();
        for (Callable<Object> task : tasks) {
            futures.add(pool.submit(task));
        }
        gate.countDown();

        int successes = 0;
        int inProgress = 0;
        SafeResponse winner = null;
        for (Future<Object> future : futures) {
            Object result = future.get(10, TimeUnit.SECONDS);
            if (result instanceof SafeResponse response) {
                successes++;
                winner = response;
            } else if (result == ErrorCode.DUPLICATE_COMMAND) {
                inProgress++;
            }
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(1, executions.get(), "action must run at most once");
        assertTrue(successes >= 1);
        assertEquals(16, successes + inProgress);
        assertEquals("resp:race", winner.responsePayloadReference());

        SafeResponse replay = service.execute(
                accountId,
                "SubmitPeerScore",
                "race-key",
                body,
                () -> new SafeResponse(200, "should-not-run"));
        assertEquals(winner, replay);
        assertEquals(1, executions.get());
    }

    @Test
    void expiryAllowsReReserveAndReExecute() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        IdempotencyService service = new IdempotencyService(store);
        UUID accountId = UuidV7.newId();
        byte[] body = "{\"score\":4}".getBytes(StandardCharsets.UTF_8);
        AtomicInteger executions = new AtomicInteger();

        SafeResponse first = service.execute(
                accountId,
                "SubmitPeerScore",
                "expire-key",
                body,
                () -> {
                    executions.incrementAndGet();
                    return new SafeResponse(200, "resp:first");
                });
        assertEquals(1, executions.get());

        service.expire(accountId, "SubmitPeerScore", "expire-key");

        SafeResponse second = service.execute(
                accountId,
                "SubmitPeerScore",
                "expire-key",
                body,
                () -> {
                    executions.incrementAndGet();
                    return new SafeResponse(200, "resp:second");
                });

        assertEquals(2, executions.get());
        assertNotEquals(first.responsePayloadReference(), second.responsePayloadReference());
        assertEquals("resp:second", second.responsePayloadReference());
    }

    @Test
    void rollbackOnActionFailureAllowsRetry() {
        InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
        IdempotencyService service = new IdempotencyService(store);
        UUID accountId = UuidV7.newId();
        byte[] body = "{\"score\":5}".getBytes(StandardCharsets.UTF_8);
        AtomicInteger executions = new AtomicInteger();

        assertThrows(
                IllegalStateException.class,
                () -> service.execute(
                        accountId,
                        "SubmitPeerScore",
                        "rollback-key",
                        body,
                        () -> {
                            executions.incrementAndGet();
                            throw new IllegalStateException("transient failure");
                        }));
        assertEquals(1, executions.get());

        SafeResponse recovered = service.execute(
                accountId,
                "SubmitPeerScore",
                "rollback-key",
                body,
                () -> {
                    executions.incrementAndGet();
                    return new SafeResponse(200, "resp:recovered");
                });

        assertEquals(2, executions.get());
        assertEquals("resp:recovered", recovered.responsePayloadReference());
    }

    @Test
    void safeResponseRejectsPrivateRawReferences() {
        assertThrows(
                IllegalArgumentException.class, () -> new SafeResponse(200, "token-secret-value"));
        assertThrows(IllegalArgumentException.class, () -> new SafeResponse(200, "user@example.com"));
    }

    static final class InMemoryIdempotencyStore implements IdempotencyStore {
        private final Map<String, Mutable> entries = new ConcurrentHashMap<>();

        @Override
        public synchronized ReserveResult tryReserve(String storageKey, String requestHash) {
            Mutable existing = entries.get(storageKey);
            if (existing == null) {
                entries.put(storageKey, new Mutable(requestHash));
                return ReserveResult.reserved();
            }
            if (!existing.requestHash.equals(requestHash)) {
                return ReserveResult.conflict(existing.toRecord());
            }
            if (existing.complete) {
                return ReserveResult.replay(existing.toRecord());
            }
            return ReserveResult.inProgress(existing.toRecord());
        }

        @Override
        public synchronized void complete(
                String storageKey,
                String requestHash,
                int responseCode,
                String responsePayloadReference) {
            Mutable entry = entries.get(storageKey);
            if (entry == null || !entry.requestHash.equals(requestHash)) {
                throw new IllegalStateException("missing reservation");
            }
            entry.responseCode = responseCode;
            entry.responsePayloadReference = responsePayloadReference;
            entry.complete = true;
        }

        @Override
        public synchronized void release(String storageKey, String requestHash) {
            Mutable entry = entries.get(storageKey);
            if (entry == null || entry.complete) {
                return;
            }
            if (entry.requestHash.equals(requestHash)) {
                entries.remove(storageKey);
            }
        }

        @Override
        public synchronized void expire(String storageKey) {
            entries.remove(storageKey);
        }

        @Override
        public synchronized Optional<IdempotentRecord> find(String storageKey) {
            Mutable entry = entries.get(storageKey);
            return entry == null ? Optional.empty() : Optional.of(entry.toRecord());
        }

        static final class Mutable {
            final String requestHash;
            Integer responseCode;
            String responsePayloadReference;
            boolean complete;

            Mutable(String requestHash) {
                this.requestHash = requestHash;
            }

            IdempotentRecord toRecord() {
                return new IdempotentRecord(
                        requestHash, responseCode, responsePayloadReference, complete);
            }
        }
    }
}
