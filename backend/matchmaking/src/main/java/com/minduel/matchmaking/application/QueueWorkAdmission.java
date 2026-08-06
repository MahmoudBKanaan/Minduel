package com.minduel.matchmaking.application;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Bounded worker admission for new matchmaking work; active battles never use this guard. */
public final class QueueWorkAdmission {
    public static final int DEFAULT_MAX_CONCURRENCY = 32;
    public static final int DEFAULT_MAX_PENDING = 256;
    public static final Duration DEFAULT_ACQUISITION_TIMEOUT = Duration.ofMillis(50);

    private final Semaphore workers;
    private final int maximumPending;
    private final Duration acquisitionTimeout;
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicInteger active = new AtomicInteger();

    public QueueWorkAdmission() {
        this(DEFAULT_MAX_CONCURRENCY, DEFAULT_MAX_PENDING, DEFAULT_ACQUISITION_TIMEOUT);
    }

    public QueueWorkAdmission(int maximumConcurrency, int maximumPending, Duration acquisitionTimeout) {
        if (maximumConcurrency < 1 || maximumPending < 0 || acquisitionTimeout.isNegative()) {
            throw new IllegalArgumentException("queue worker bounds are invalid");
        }
        this.workers = new Semaphore(maximumConcurrency, true);
        this.maximumPending = maximumPending;
        this.acquisitionTimeout = acquisitionTimeout;
    }

    public Optional<Lease> tryAcquire() {
        if (workers.tryAcquire()) {
            active.incrementAndGet();
            return Optional.of(new Lease());
        }
        int waiting = pending.incrementAndGet();
        if (waiting > maximumPending) {
            pending.decrementAndGet();
            return Optional.empty();
        }
        try {
            boolean acquired = workers.tryAcquire(acquisitionTimeout.toMillis(), TimeUnit.MILLISECONDS);
            pending.decrementAndGet();
            if (!acquired) {
                return Optional.empty();
            }
            active.incrementAndGet();
            return Optional.of(new Lease());
        } catch (InterruptedException exception) {
            pending.decrementAndGet();
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    public int activeWorkers() {
        return active.get();
    }

    public int pendingWorkers() {
        return pending.get();
    }

    public final class Lease implements AutoCloseable {
        private final AtomicBoolean closed = new AtomicBoolean();

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                active.decrementAndGet();
                workers.release();
            }
        }
    }
}
