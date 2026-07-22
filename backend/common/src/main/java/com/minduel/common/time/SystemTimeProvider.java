package com.minduel.common.time;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/** Production {@link TimeProvider} backed by a UTC system clock. */
public final class SystemTimeProvider implements TimeProvider {
    private final Clock clock;

    public SystemTimeProvider() {
        this(Clock.systemUTC());
    }

    public SystemTimeProvider(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Instant now() {
        return clock.instant();
    }

    public Clock clock() {
        return clock;
    }
}
