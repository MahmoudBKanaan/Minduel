package com.minduel.matchmaking.infrastructure.redis;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

/** Explicit keys and arguments for {@code atomic_reserve.lua}. */
public record AtomicReservationCommand(
        String queueKey,
        String queueMemberKeyA,
        String queueMemberKeyB,
        String liveContextKeyA,
        String liveContextKeyB,
        String reservationKey,
        String eligibilityKey,
        UUID accountA,
        UUID accountB,
        String expectedPartition,
        String expectedLiveA,
        String expectedLiveB,
        String expectedEligibility,
        UUID matchId,
        String leaseVersion,
        long expiryEpochMillis,
        Duration reservationTtl,
        Duration liveContextTtl,
        String decisions) {

    public AtomicReservationCommand {
        Objects.requireNonNull(queueKey, "queueKey");
        Objects.requireNonNull(queueMemberKeyA, "queueMemberKeyA");
        Objects.requireNonNull(queueMemberKeyB, "queueMemberKeyB");
        Objects.requireNonNull(liveContextKeyA, "liveContextKeyA");
        Objects.requireNonNull(liveContextKeyB, "liveContextKeyB");
        Objects.requireNonNull(reservationKey, "reservationKey");
        Objects.requireNonNull(eligibilityKey, "eligibilityKey");
        Objects.requireNonNull(accountA, "accountA");
        Objects.requireNonNull(accountB, "accountB");
        Objects.requireNonNull(expectedPartition, "expectedPartition");
        Objects.requireNonNull(expectedLiveA, "expectedLiveA");
        Objects.requireNonNull(expectedLiveB, "expectedLiveB");
        Objects.requireNonNull(expectedEligibility, "expectedEligibility");
        Objects.requireNonNull(matchId, "matchId");
        Objects.requireNonNull(leaseVersion, "leaseVersion");
        Objects.requireNonNull(reservationTtl, "reservationTtl");
        Objects.requireNonNull(liveContextTtl, "liveContextTtl");
        Objects.requireNonNull(decisions, "decisions");
        if (accountA.equals(accountB)) {
            throw new IllegalArgumentException("accountA and accountB must differ");
        }
        if (reservationTtl.isZero() || reservationTtl.isNegative()) {
            throw new IllegalArgumentException("reservationTtl must be positive");
        }
        if (liveContextTtl.isZero() || liveContextTtl.isNegative()) {
            throw new IllegalArgumentException("liveContextTtl must be positive");
        }
    }
}
