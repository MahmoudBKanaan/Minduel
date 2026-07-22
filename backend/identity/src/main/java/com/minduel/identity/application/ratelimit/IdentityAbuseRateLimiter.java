package com.minduel.identity.application.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Identity abuse rate limits (KB anti-spam / auth):
 *
 * <ul>
 *   <li>Registration: 5/hour and 20/day per IP; 3/day per device-risk identity
 *   <li>Authentication failures: 10 per 15 minutes per account+IP
 * </ul>
 */
public final class IdentityAbuseRateLimiter {
    public static final int REGISTRATION_PER_IP_PER_HOUR = 5;
    public static final int REGISTRATION_PER_IP_PER_DAY = 20;
    public static final int REGISTRATION_PER_DEVICE_RISK_PER_DAY = 3;
    public static final int AUTH_FAILURES_PER_ACCOUNT_IP_PER_15_MIN = 10;

    private static final Duration HOUR = Duration.ofHours(1);
    private static final Duration DAY = Duration.ofDays(1);
    private static final Duration FIFTEEN_MIN = Duration.ofMinutes(15);

    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> windows = new ConcurrentHashMap<>();

    public IdentityAbuseRateLimiter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean tryRegister(String ipAddress, String deviceRiskIdentity) {
        Objects.requireNonNull(ipAddress, "ipAddress");
        Objects.requireNonNull(deviceRiskIdentity, "deviceRiskIdentity");
        Instant now = clock.instant();
        if (!tryAcquire("reg-ip-hour:" + ipAddress, now, HOUR, REGISTRATION_PER_IP_PER_HOUR)) {
            return false;
        }
        if (!tryAcquire("reg-ip-day:" + ipAddress, now, DAY, REGISTRATION_PER_IP_PER_DAY)) {
            return false;
        }
        return tryAcquire(
                "reg-device-day:" + deviceRiskIdentity,
                now,
                DAY,
                REGISTRATION_PER_DEVICE_RISK_PER_DAY);
    }

    public boolean tryAuthFailure(String accountKey, String ipAddress) {
        Objects.requireNonNull(accountKey, "accountKey");
        Objects.requireNonNull(ipAddress, "ipAddress");
        Instant now = clock.instant();
        String key = "auth-fail:" + accountKey + "|" + ipAddress;
        return tryAcquire(key, now, FIFTEEN_MIN, AUTH_FAILURES_PER_ACCOUNT_IP_PER_15_MIN);
    }

    /** Records an authentication failure; returns false when the limit is exceeded. */
    public boolean recordAuthFailureWithinLimit(String accountKey, String ipAddress) {
        return tryAuthFailure(accountKey, ipAddress);
    }

    private boolean tryAcquire(String key, Instant now, Duration window, int limit) {
        Deque<Instant> q = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            Instant cutoff = now.minus(window);
            while (!q.isEmpty() && q.peekFirst().isBefore(cutoff)) {
                q.removeFirst();
            }
            if (q.size() >= limit) {
                return false;
            }
            q.addLast(now);
            return true;
        }
    }
}
