package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.resilience.ExternalCallPolicy;
import com.minduel.common.resilience.ExternalCallPolicy.BulkheadRejectedException;
import com.minduel.common.resilience.ExternalCallPolicy.CallTimeoutException;
import com.minduel.common.resilience.ExternalCallPolicy.CircuitOpenException;
import com.minduel.common.resilience.ExternalCallPolicy.CircuitState;
import com.minduel.common.resilience.ExternalCallPolicy.Idempotency;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ExternalCallPolicyTest {

    @Test
    void timeoutAbortsSlowCall() {
        ExternalCallPolicy policy = ExternalCallPolicy.builder("livekit-grant")
                .timeout(Duration.ofMillis(50))
                .build();
        Exception ex = assertThrows(
                Exception.class,
                () -> policy.execute(() -> {
                    Thread.sleep(500);
                    return "ok";
                }));
        assertInstanceOf(CallTimeoutException.class, ex);
    }

    @Test
    void nonIdempotentDefaultDoesNotRetry() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        ExternalCallPolicy policy = ExternalCallPolicy.named("join-queue");
        assertEquals(Idempotency.NON_IDEMPOTENT, policy.idempotency());
        assertEquals(1, policy.maxAttempts());

        assertThrows(
                IllegalStateException.class,
                () -> policy.execute(() -> {
                    attempts.incrementAndGet();
                    throw new IllegalStateException("fail");
                }));
        assertEquals(1, attempts.get());
    }

    @Test
    void idempotentRetryIsBounded() {
        AtomicInteger attempts = new AtomicInteger();
        ExternalCallPolicy policy = ExternalCallPolicy.builder("status-read")
                .idempotency(Idempotency.IDEMPOTENT)
                .maxAttempts(3)
                .retryBackoff(Duration.ofMillis(1), Duration.ofMillis(5))
                .timeout(Duration.ofSeconds(2))
                .circuitBreaker(100, Duration.ofSeconds(30))
                .build();

        assertThrows(
                IllegalStateException.class,
                () -> policy.execute(() -> {
                    attempts.incrementAndGet();
                    throw new IllegalStateException("transient");
                }));
        assertEquals(3, attempts.get());
    }

    @Test
    void circuitOpensAfterFailureThreshold() {
        ExternalCallPolicy policy = ExternalCallPolicy.builder("provider")
                .timeout(Duration.ofSeconds(1))
                .circuitBreaker(2, Duration.ofMinutes(5))
                .build();

        for (int i = 0; i < 2; i++) {
            assertThrows(
                    IllegalStateException.class,
                    () -> policy.execute(() -> {
                        throw new IllegalStateException("down");
                    }));
        }
        assertEquals(CircuitState.OPEN, policy.circuitState());
        Exception open = assertThrows(Exception.class, () -> policy.execute(() -> "nope"));
        assertInstanceOf(CircuitOpenException.class, open);
    }

    @Test
    void bulkheadRejectsWhenSaturated() throws Exception {
        ExternalCallPolicy policy = ExternalCallPolicy.builder("db")
                .timeout(Duration.ofSeconds(2))
                .bulkhead(1, Duration.ZERO)
                .build();

        CountDownLatch inCall = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<String> held = pool.submit(() -> policy.execute(() -> {
            inCall.countDown();
            release.await(5, TimeUnit.SECONDS);
            return "held";
        }));

        assertTrue(inCall.await(2, TimeUnit.SECONDS));
        Exception rejected = assertThrows(Exception.class, () -> policy.execute(() -> "other"));
        assertInstanceOf(BulkheadRejectedException.class, rejected);

        release.countDown();
        assertEquals("held", held.get(2, TimeUnit.SECONDS));
        pool.shutdown();
    }

    @Test
    void registryResolvesNamedPolicies() {
        ExternalCallPolicy.Registry registry = new ExternalCallPolicy.Registry();
        registry.register(ExternalCallPolicy.named("fcm"));
        registry.register(ExternalCallPolicy.idempotentNamed("catalogue-read"));
        assertEquals("fcm", registry.require("fcm").name());
        assertEquals(Idempotency.IDEMPOTENT, registry.require("catalogue-read").idempotency());
        assertTrue(registry.require("catalogue-read").maxAttempts() > 1);
    }
}
