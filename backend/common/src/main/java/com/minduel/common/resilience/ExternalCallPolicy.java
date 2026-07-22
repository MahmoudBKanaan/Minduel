package com.minduel.common.resilience;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

/**
 * Named external-call policies: timeout, retry, circuit breaker and bulkhead (KB NFR / D-031).
 *
 * <p>Default for {@link Idempotency#NON_IDEMPOTENT} is <strong>no retry</strong>. Idempotent calls
 * may use bounded retries with exponential backoff.
 */
public final class ExternalCallPolicy {
    public enum Idempotency {
        /** Safe to retry (e.g. GET status, idempotent PUT). */
        IDEMPOTENT,
        /** Must not retry by default (e.g. charge, join queue without idempotency key). */
        NON_IDEMPOTENT
    }

    public enum CircuitState {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private final String name;
    private final Duration timeout;
    private final int maxAttempts;
    private final Duration retryBaseBackoff;
    private final Duration retryMaxBackoff;
    private final Idempotency idempotency;
    private final int bulkheadPermits;
    private final Duration bulkheadWait;
    private final int circuitFailureThreshold;
    private final Duration circuitOpenDuration;
    private final Predicate<Exception> retryOn;

    private final Semaphore bulkhead;
    private final AtomicInteger consecutiveFailures = new AtomicInteger();
    private final AtomicReference<CircuitState> circuitState = new AtomicReference<>(CircuitState.CLOSED);
    private final AtomicLong circuitOpenedAtMillis = new AtomicLong();

    private ExternalCallPolicy(Builder builder) {
        this.name = builder.name;
        this.timeout = builder.timeout;
        this.idempotency = builder.idempotency;
        this.maxAttempts = builder.maxAttempts;
        this.retryBaseBackoff = builder.retryBaseBackoff;
        this.retryMaxBackoff = builder.retryMaxBackoff;
        this.bulkheadPermits = builder.bulkheadPermits;
        this.bulkheadWait = builder.bulkheadWait;
        this.circuitFailureThreshold = builder.circuitFailureThreshold;
        this.circuitOpenDuration = builder.circuitOpenDuration;
        this.retryOn = builder.retryOn;
        this.bulkhead = new Semaphore(builder.bulkheadPermits, true);
    }

    public String name() {
        return name;
    }

    public Duration timeout() {
        return timeout;
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    public Idempotency idempotency() {
        return idempotency;
    }

    public CircuitState circuitState() {
        maybeHalfOpen(System.currentTimeMillis());
        return circuitState.get();
    }

    public int bulkheadAvailablePermits() {
        return bulkhead.availablePermits();
    }

    /**
     * Named defaults: short timeout, bulkhead, circuit breaker; <strong>no retry</strong> unless
     * marked idempotent.
     */
    public static ExternalCallPolicy named(String name) {
        return builder(name).build();
    }

    public static ExternalCallPolicy idempotentNamed(String name) {
        return builder(name).idempotency(Idempotency.IDEMPOTENT).maxAttempts(3).build();
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    public <T> T execute(Callable<T> call) throws Exception {
        Objects.requireNonNull(call, "call");
        long now = System.currentTimeMillis();
        maybeHalfOpen(now);
        if (circuitState.get() == CircuitState.OPEN) {
            throw new CircuitOpenException(name);
        }

        boolean acquired;
        try {
            acquired = bulkhead.tryAcquire(bulkheadWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BulkheadRejectedException(name, ex);
        }
        if (!acquired) {
            throw new BulkheadRejectedException(name);
        }

        try {
            return executeWithRetry(call);
        } finally {
            bulkhead.release();
        }
    }

    private <T> T executeWithRetry(Callable<T> call) throws Exception {
        int attempts = Math.max(1, maxAttempts);
        if (idempotency == Idempotency.NON_IDEMPOTENT) {
            attempts = 1;
        }
        Exception last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            try {
                T result = callWithTimeout(call);
                onSuccess();
                return result;
            } catch (Exception ex) {
                last = ex;
                onFailure();
                boolean more = attempt < attempts && retryOn.test(ex);
                if (!more) {
                    break;
                }
                sleepQuietly(backoffDelay(attempt));
            }
        }
        throw last == null ? new IllegalStateException("call failed without exception") : last;
    }

    private <T> T callWithTimeout(Callable<T> call) throws Exception {
        // Cooperative timeout: run on caller thread with deadline check wrapper is insufficient for
        // blocking I/O; we interrupt a worker thread after the timeout.
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "external-call-" + name);
            t.setDaemon(true);
            return t;
        });
        try {
            java.util.concurrent.Future<T> future = executor.submit(call);
            try {
                return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.TimeoutException ex) {
                future.cancel(true);
                throw new CallTimeoutException(name, timeout, ex);
            } catch (java.util.concurrent.ExecutionException ex) {
                Throwable cause = ex.getCause();
                if (cause instanceof Exception exception) {
                    throw exception;
                }
                if (cause instanceof Error error) {
                    throw error;
                }
                throw new Exception(cause);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    Duration backoffDelay(int attempt) {
        long multiplier = 1L << Math.min(Math.max(attempt - 1, 0), 16);
        Duration candidate = retryBaseBackoff.multipliedBy(multiplier);
        return candidate.compareTo(retryMaxBackoff) > 0 ? retryMaxBackoff : candidate;
    }

    private void onSuccess() {
        consecutiveFailures.set(0);
        circuitState.set(CircuitState.CLOSED);
    }

    private void onFailure() {
        int failures = consecutiveFailures.incrementAndGet();
        if (failures >= circuitFailureThreshold) {
            circuitState.set(CircuitState.OPEN);
            circuitOpenedAtMillis.set(System.currentTimeMillis());
        }
    }

    private void maybeHalfOpen(long nowMillis) {
        if (circuitState.get() == CircuitState.OPEN) {
            if (nowMillis - circuitOpenedAtMillis.get() >= circuitOpenDuration.toMillis()) {
                circuitState.compareAndSet(CircuitState.OPEN, CircuitState.HALF_OPEN);
                consecutiveFailures.set(0);
            }
        }
    }

    private static void sleepQuietly(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    public static final class Builder {
        private final String name;
        private Duration timeout = Duration.ofSeconds(3);
        private Idempotency idempotency = Idempotency.NON_IDEMPOTENT;
        private int maxAttempts = 1;
        private Duration retryBaseBackoff = Duration.ofMillis(50);
        private Duration retryMaxBackoff = Duration.ofSeconds(2);
        private int bulkheadPermits = 32;
        private Duration bulkheadWait = Duration.ZERO;
        private int circuitFailureThreshold = 5;
        private Duration circuitOpenDuration = Duration.ofSeconds(30);
        private Predicate<Exception> retryOn =
                ex -> !(ex instanceof BulkheadRejectedException) && !(ex instanceof CircuitOpenException);

        private Builder(String name) {
            if (name == null || name.isBlank() || name.length() > 64) {
                throw new IllegalArgumentException("name must be 1..64 characters");
            }
            this.name = name.trim();
        }

        public Builder timeout(Duration timeout) {
            this.timeout = Objects.requireNonNull(timeout, "timeout");
            if (timeout.isZero() || timeout.isNegative()) {
                throw new IllegalArgumentException("timeout must be positive");
            }
            return this;
        }

        public Builder idempotency(Idempotency idempotency) {
            this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
            if (idempotency == Idempotency.NON_IDEMPOTENT) {
                this.maxAttempts = 1;
            }
            return this;
        }

        public Builder maxAttempts(int maxAttempts) {
            if (maxAttempts < 1) {
                throw new IllegalArgumentException("maxAttempts must be >= 1");
            }
            this.maxAttempts = maxAttempts;
            return this;
        }

        public Builder retryBackoff(Duration base, Duration max) {
            this.retryBaseBackoff = Objects.requireNonNull(base, "base");
            this.retryMaxBackoff = Objects.requireNonNull(max, "max");
            if (base.isZero() || base.isNegative() || max.compareTo(base) < 0) {
                throw new IllegalArgumentException("invalid retry backoff");
            }
            return this;
        }

        public Builder bulkhead(int permits, Duration wait) {
            if (permits < 1) {
                throw new IllegalArgumentException("permits must be >= 1");
            }
            this.bulkheadPermits = permits;
            this.bulkheadWait = Objects.requireNonNull(wait, "wait");
            if (wait.isNegative()) {
                throw new IllegalArgumentException("wait must be non-negative");
            }
            return this;
        }

        public Builder circuitBreaker(int failureThreshold, Duration openDuration) {
            if (failureThreshold < 1) {
                throw new IllegalArgumentException("failureThreshold must be >= 1");
            }
            this.circuitFailureThreshold = failureThreshold;
            this.circuitOpenDuration = Objects.requireNonNull(openDuration, "openDuration");
            if (openDuration.isZero() || openDuration.isNegative()) {
                throw new IllegalArgumentException("openDuration must be positive");
            }
            return this;
        }

        public Builder retryOn(Predicate<Exception> retryOn) {
            this.retryOn = Objects.requireNonNull(retryOn, "retryOn");
            return this;
        }

        public ExternalCallPolicy build() {
            if (idempotency == Idempotency.NON_IDEMPOTENT) {
                maxAttempts = 1;
            }
            return new ExternalCallPolicy(this);
        }
    }

    /** Registry of named policies for dependency injection. */
    public static final class Registry {
        private final ConcurrentHashMap<String, ExternalCallPolicy> policies = new ConcurrentHashMap<>();

        public ExternalCallPolicy register(ExternalCallPolicy policy) {
            policies.put(policy.name(), policy);
            return policy;
        }

        public ExternalCallPolicy require(String name) {
            ExternalCallPolicy policy = policies.get(name);
            if (policy == null) {
                throw new IllegalArgumentException("unknown external call policy: " + name);
            }
            return policy;
        }
    }

    public static final class CallTimeoutException extends Exception {
        public CallTimeoutException(String policyName, Duration timeout, Throwable cause) {
            super("external call timed out policy=" + policyName + " timeout=" + timeout, cause);
        }
    }

    public static final class CircuitOpenException extends Exception {
        public CircuitOpenException(String policyName) {
            super("circuit open for policy=" + policyName);
        }
    }

    public static final class BulkheadRejectedException extends Exception {
        public BulkheadRejectedException(String policyName) {
            super("bulkhead rejected policy=" + policyName);
        }

        public BulkheadRejectedException(String policyName, Throwable cause) {
            super("bulkhead rejected policy=" + policyName, cause);
        }
    }
}
