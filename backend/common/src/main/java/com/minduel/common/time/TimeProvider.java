package com.minduel.common.time;

import java.time.Instant;

/**
 * Port for the current time. Domain and application code should depend on this interface so tests
 * can inject a fixed clock (KB validation / deterministic battle timers).
 */
@FunctionalInterface
public interface TimeProvider {
    /** Current instant in UTC timeline (Java {@link Instant} is always UTC-based). */
    Instant now();
}
