package com.minduel.common.time;

import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Test {@link TimeProvider} that returns a fixed instant, optionally advanceable for deterministic
 * timer tests.
 */
public final class FixedTimeProvider implements TimeProvider {
    private final AtomicReference<Instant> instant;

    public FixedTimeProvider(Instant instant) {
        this.instant = new AtomicReference<>(Objects.requireNonNull(instant, "instant"));
    }

    public static FixedTimeProvider at(Instant instant) {
        return new FixedTimeProvider(instant);
    }

    public static FixedTimeProvider atEpochMilli(long epochMilli) {
        return new FixedTimeProvider(Instant.ofEpochMilli(epochMilli));
    }

    @Override
    public Instant now() {
        return instant.get();
    }

    /** Replaces the fixed instant (for step-wise deterministic tests). */
    public void set(Instant next) {
        instant.set(Objects.requireNonNull(next, "next"));
    }

    /** Advances the fixed instant by {@code millis} milliseconds. */
    public Instant advanceMillis(long millis) {
        return instant.updateAndGet(current -> current.plusMillis(millis));
    }
}
