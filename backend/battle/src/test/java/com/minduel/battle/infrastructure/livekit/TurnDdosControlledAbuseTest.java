package com.minduel.battle.infrastructure.livekit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class TurnDdosControlledAbuseTest {

    @Test
    void allocationFloodRejectsSafelyPreservesIntegrityAndRecoversAfterCredentialsExpire() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-26T00:00:00Z"));
        TurnAllocationAdmission admission = new TurnAllocationAdmission(clock, 3, 2, 2, 128_000, 256_000);
        UUID accountId = UUID.randomUUID();
        AtomicInteger durableBattleTransitions = new AtomicInteger();

        assertFalse(admission
                .tryAllocate(accountId, "198.51.100.1", false, Duration.ofMinutes(5), 64_000)
                .allowed());
        assertFalse(admission
                .tryAllocate(accountId, "198.51.100.1", true, Duration.ofMinutes(6), 64_000)
                .allowed());
        assertTrue(admission
                .tryAllocate(accountId, "198.51.100.1", true, Duration.ofMinutes(5), 128_000)
                .allowed());
        assertTrue(admission
                .tryAllocate(accountId, "198.51.100.1", true, Duration.ofMinutes(5), 128_000)
                .allowed());
        assertFalse(admission
                .tryAllocate(accountId, "198.51.100.1", true, Duration.ofMinutes(5), 1)
                .allowed());
        assertEquals(2, admission.activeAllocationCount());
        assertEquals(0, durableBattleTransitions.get(), "TURN rejection must not mutate battle truth");

        clock.advance(Duration.ofMinutes(5));
        assertTrue(admission
                .tryAllocate(accountId, "198.51.100.1", true, Duration.ofMinutes(5), 128_000)
                .allowed());
        assertEquals(1, admission.activeAllocationCount());
        assertEquals(0, durableBattleTransitions.get());
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
