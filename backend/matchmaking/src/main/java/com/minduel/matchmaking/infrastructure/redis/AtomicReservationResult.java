package com.minduel.matchmaking.infrastructure.redis;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Mapped outcome of an atomic reservation script invocation. */
public record AtomicReservationResult(
        AtomicReservationResultCode code, UUID matchId, String leaseVersion) {

    public AtomicReservationResult {
        Objects.requireNonNull(code, "code");
    }

    public boolean isSuccess() {
        return code == AtomicReservationResultCode.OK;
    }

    public Optional<UUID> matchIdOptional() {
        return Optional.ofNullable(matchId);
    }

    public static AtomicReservationResult success(UUID matchId, String leaseVersion) {
        return new AtomicReservationResult(AtomicReservationResultCode.OK, matchId, leaseVersion);
    }

    public static AtomicReservationResult failure(AtomicReservationResultCode code) {
        if (code == AtomicReservationResultCode.OK) {
            throw new IllegalArgumentException("use success() for OK");
        }
        return new AtomicReservationResult(code, null, null);
    }
}
