package com.minduel.battle.infrastructure.livekit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Application-side admission for issuance of time-limited TURN allocation credentials. Coturn
 * independently enforces the same node/user/bandwidth limits.
 */
public final class TurnAllocationAdmission {
    public static final Duration MAX_CREDENTIAL_TTL = Duration.ofMinutes(5);
    public static final int DEFAULT_GLOBAL_LIMIT = 10_000;
    public static final int DEFAULT_IP_LIMIT = 12;
    public static final int DEFAULT_ACCOUNT_LIMIT = 12;
    public static final long DEFAULT_ALLOCATION_BPS = 128_000L;
    public static final long DEFAULT_ACCOUNT_BPS = 512_000L;

    private final Clock clock;
    private final int globalLimit;
    private final int ipLimit;
    private final int accountLimit;
    private final long allocationBps;
    private final long accountBps;
    private final Map<UUID, Allocation> allocations = new HashMap<>();

    public TurnAllocationAdmission(Clock clock) {
        this(
                clock,
                DEFAULT_GLOBAL_LIMIT,
                DEFAULT_IP_LIMIT,
                DEFAULT_ACCOUNT_LIMIT,
                DEFAULT_ALLOCATION_BPS,
                DEFAULT_ACCOUNT_BPS);
    }

    public TurnAllocationAdmission(
            Clock clock, int globalLimit, int ipLimit, int accountLimit, long allocationBps, long accountBps) {
        this.clock = Objects.requireNonNull(clock, "clock");
        if (globalLimit < 1 || ipLimit < 1 || accountLimit < 1 || allocationBps < 1 || accountBps < allocationBps) {
            throw new IllegalArgumentException("TURN allocation bounds are invalid");
        }
        this.globalLimit = globalLimit;
        this.ipLimit = ipLimit;
        this.accountLimit = accountLimit;
        this.allocationBps = allocationBps;
        this.accountBps = accountBps;
    }

    public synchronized Decision tryAllocate(
            UUID accountId, String sourceIp, boolean authenticated, Duration credentialTtl, long requestedBps) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(sourceIp, "sourceIp");
        Objects.requireNonNull(credentialTtl, "credentialTtl");
        Instant now = clock.instant();
        pruneExpired(now);
        if (!authenticated) {
            return Decision.reject("AUTHENTICATION_REQUIRED");
        }
        if (credentialTtl.isZero() || credentialTtl.isNegative() || credentialTtl.compareTo(MAX_CREDENTIAL_TTL) > 0) {
            return Decision.reject("INVALID_CREDENTIAL_TTL");
        }
        if (requestedBps < 1 || requestedBps > allocationBps) {
            return Decision.reject("BANDWIDTH_LIMIT");
        }
        long accountBandwidth = allocations.values().stream()
                .filter(allocation -> allocation.accountId().equals(accountId))
                .mapToLong(Allocation::bitsPerSecond)
                .sum();
        if (accountBandwidth + requestedBps > accountBps) {
            return Decision.reject("ACCOUNT_BANDWIDTH_LIMIT");
        }
        if (allocations.size() >= globalLimit
                || countByIp(sourceIp) >= ipLimit
                || countByAccount(accountId) >= accountLimit) {
            return Decision.reject("ALLOCATION_LIMIT");
        }
        UUID allocationId = UUID.randomUUID();
        allocations.put(
                allocationId, new Allocation(allocationId, accountId, sourceIp, requestedBps, now.plus(credentialTtl)));
        return Decision.allow(allocationId);
    }

    public synchronized void release(UUID allocationId) {
        allocations.remove(Objects.requireNonNull(allocationId, "allocationId"));
    }

    public synchronized int activeAllocationCount() {
        pruneExpired(clock.instant());
        return allocations.size();
    }

    private long countByIp(String sourceIp) {
        return allocations.values().stream()
                .filter(allocation -> allocation.sourceIp().equals(sourceIp))
                .count();
    }

    private long countByAccount(UUID accountId) {
        return allocations.values().stream()
                .filter(allocation -> allocation.accountId().equals(accountId))
                .count();
    }

    private void pruneExpired(Instant now) {
        Iterator<Allocation> iterator = allocations.values().iterator();
        while (iterator.hasNext()) {
            if (!iterator.next().expiresAt().isAfter(now)) {
                iterator.remove();
            }
        }
    }

    private record Allocation(UUID id, UUID accountId, String sourceIp, long bitsPerSecond, Instant expiresAt) {}

    public record Decision(boolean allowed, String reason, UUID allocationId) {
        static Decision allow(UUID allocationId) {
            return new Decision(true, "ADMITTED", allocationId);
        }

        static Decision reject(String reason) {
            return new Decision(false, reason, null);
        }
    }
}
