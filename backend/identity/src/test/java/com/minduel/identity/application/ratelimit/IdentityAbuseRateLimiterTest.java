package com.minduel.identity.application.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Registration: 5/hour and 20/day per IP, 3/day per device-risk identity; authentication failures:
 * 10/15 minutes per account+IP (KB anti-spam).
 */
class IdentityAbuseRateLimiterTest {

    private AtomicReference<Instant> now;
    private IdentityAbuseRateLimiter limiter;

    @BeforeEach
    void setUp() {
        now = new AtomicReference<>(Instant.parse("2026-07-21T14:00:00Z"));
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        limiter = new IdentityAbuseRateLimiter(clock);
    }

    @Test
    void registrationLimitedToFivePerHourPerIp() {
        String ip = "198.51.100.10";
        for (int i = 0; i < IdentityAbuseRateLimiter.REGISTRATION_PER_IP_PER_HOUR; i++) {
            assertTrue(limiter.tryRegister(ip, "device-risk-" + i), "attempt " + i);
        }
        assertFalse(limiter.tryRegister(ip, "device-risk-extra"));
        // Different IP still allowed.
        assertTrue(limiter.tryRegister("198.51.100.11", "device-risk-other"));
    }

    @Test
    void registrationLimitedToTwentyPerDayPerIp() {
        String ip = "198.51.100.20";
        // Spread across hours so hour limit is not hit first (5/hour, 20/day).
        int allowed = 0;
        for (int hour = 0; hour < 6; hour++) {
            now.set(Instant.parse("2026-07-21T14:00:00Z").plus(Duration.ofHours(hour)));
            for (int i = 0; i < IdentityAbuseRateLimiter.REGISTRATION_PER_IP_PER_HOUR; i++) {
                if (limiter.tryRegister(ip, "day-device-" + hour + "-" + i)) {
                    allowed++;
                }
            }
        }
        assertEquals(IdentityAbuseRateLimiter.REGISTRATION_PER_IP_PER_DAY, allowed);
        assertFalse(limiter.tryRegister(ip, "day-device-overflow"));
    }

    @Test
    void registrationLimitedToThreePerDayPerDeviceRiskIdentity() {
        String deviceRisk = "risk-fingerprint-abc";
        assertTrue(limiter.tryRegister("203.0.113.1", deviceRisk));
        assertTrue(limiter.tryRegister("203.0.113.2", deviceRisk));
        assertTrue(limiter.tryRegister("203.0.113.3", deviceRisk));
        assertFalse(limiter.tryRegister("203.0.113.4", deviceRisk));
        assertEquals(3, IdentityAbuseRateLimiter.REGISTRATION_PER_DEVICE_RISK_PER_DAY);
    }

    @Test
    void authenticationFailuresLimitedToTenPerFifteenMinutesPerAccountAndIp() {
        String account = "acct-42";
        String ip = "203.0.113.50";
        for (int i = 0; i < IdentityAbuseRateLimiter.AUTH_FAILURES_PER_ACCOUNT_IP_PER_15_MIN; i++) {
            assertTrue(limiter.recordAuthFailureWithinLimit(account, ip), "failure " + i);
        }
        assertFalse(limiter.recordAuthFailureWithinLimit(account, ip));
        // Different IP for same account is a separate bucket.
        assertTrue(limiter.recordAuthFailureWithinLimit(account, "203.0.113.51"));
        // Different account for same IP is a separate bucket.
        assertTrue(limiter.recordAuthFailureWithinLimit("acct-99", ip));
    }

    @Test
    void authFailureWindowExpiresAfterFifteenMinutes() {
        String account = "acct-window";
        String ip = "203.0.113.60";
        for (int i = 0; i < 10; i++) {
            assertTrue(limiter.tryAuthFailure(account, ip));
        }
        assertFalse(limiter.tryAuthFailure(account, ip));
        now.set(now.get().plus(Duration.ofMinutes(15)).plusSeconds(1));
        assertTrue(limiter.tryAuthFailure(account, ip));
    }

    @Test
    void documentedLimitsMatchKb() {
        assertEquals(5, IdentityAbuseRateLimiter.REGISTRATION_PER_IP_PER_HOUR);
        assertEquals(20, IdentityAbuseRateLimiter.REGISTRATION_PER_IP_PER_DAY);
        assertEquals(3, IdentityAbuseRateLimiter.REGISTRATION_PER_DEVICE_RISK_PER_DAY);
        assertEquals(10, IdentityAbuseRateLimiter.AUTH_FAILURES_PER_ACCOUNT_IP_PER_15_MIN);
    }
}
