package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.time.FixedTimeProvider;
import com.minduel.common.time.SystemTimeProvider;
import com.minduel.common.time.TimeProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TimeProviderTest {

    @Test
    void systemTimeProviderUsesUtc() {
        SystemTimeProvider provider = new SystemTimeProvider();
        assertEquals(ZoneOffset.UTC, provider.clock().getZone());

        Instant before = Instant.now(Clock.systemUTC());
        Instant now = provider.now();
        Instant after = Instant.now(Clock.systemUTC());

        assertNotNull(now);
        assertTrue(!now.isBefore(before.minusSeconds(1)));
        assertTrue(!now.isAfter(after.plusSeconds(1)));
        // Instant is the UTC timeline (no zone offset applied to the value itself).
        assertEquals(
                now.toEpochMilli(), Instant.ofEpochMilli(now.toEpochMilli()).toEpochMilli());
    }

    @Test
    void fixedTimeProviderIsDeterministic() {
        Instant fixed = Instant.parse("2026-07-18T12:00:00Z");
        FixedTimeProvider provider = FixedTimeProvider.at(fixed);

        assertEquals(fixed, provider.now());
        assertEquals(fixed, provider.now());
        assertEquals(fixed, provider.now());

        Instant advanced = provider.advanceMillis(1_500);
        assertEquals(fixed.plusMillis(1_500), advanced);
        assertEquals(fixed.plusMillis(1_500), provider.now());

        provider.set(Instant.parse("2026-01-01T00:00:00Z"));
        assertEquals(Instant.parse("2026-01-01T00:00:00Z"), provider.now());
    }

    @Test
    void fixedTimeProviderAtEpochMilli() {
        FixedTimeProvider provider = FixedTimeProvider.atEpochMilli(0L);
        assertEquals(Instant.EPOCH, provider.now());
    }

    @Test
    void timeProviderPortIsInjectableForDeterministicTests() {
        Instant t0 = Instant.parse("2026-07-19T00:00:00Z");
        TimeProvider provider = FixedTimeProvider.at(t0);
        assertEquals(t0, provider.now());

        // Simulate a battle timer step without wall-clock drift.
        long reservationLeaseMs = 20_000L;
        Instant leaseExpiry = provider.now().plusMillis(reservationLeaseMs);
        assertEquals(t0.plusSeconds(20), leaseExpiry);
    }
}
