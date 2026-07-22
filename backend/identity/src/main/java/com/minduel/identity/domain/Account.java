package com.minduel.identity.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Pseudonymous account aggregate. Status transitions follow {@link AccountStatus}; {@link
 * AccountStatus#DELETED} accounts must not be reactivated.
 */
public record Account(
        UUID id,
        AccountStatus status,
        Instant createdAt,
        Instant updatedAt,
        Optional<Instant> deletionRequestedAt,
        Optional<Instant> deletedAt,
        long version) {
    public Account {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        deletionRequestedAt = Objects.requireNonNull(deletionRequestedAt, "deletionRequestedAt");
        deletedAt = Objects.requireNonNull(deletedAt, "deletedAt");
        if (version < 0) {
            throw new IllegalArgumentException("version must be nonnegative");
        }
        if (status == AccountStatus.DELETED && deletedAt.isEmpty()) {
            throw new IllegalArgumentException("DELETED requires deletedAt");
        }
        if (status == AccountStatus.DELETION_PENDING && deletionRequestedAt.isEmpty()) {
            throw new IllegalArgumentException("DELETION_PENDING requires deletionRequestedAt");
        }
        if (status != AccountStatus.DELETED && deletedAt.isPresent()) {
            throw new IllegalArgumentException("deletedAt is only valid for DELETED");
        }
    }

    public static Account active(UUID id, Instant now) {
        return new Account(id, AccountStatus.ACTIVE, now, now, Optional.empty(), Optional.empty(), 0);
    }

    public boolean isDeleted() {
        return status == AccountStatus.DELETED;
    }

    public boolean canTransitionTo(AccountStatus target) {
        return status.canTransitionTo(target);
    }

    /**
     * Transitions status with invariant checks. Prohibits any transition out of {@link
     * AccountStatus#DELETED}.
     */
    public Account transitionTo(AccountStatus target, Instant now) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(now, "now");
        if (status == AccountStatus.DELETED) {
            throw new IllegalStateException("DELETED accounts cannot be reactivated or transitioned");
        }
        if (!status.canTransitionTo(target)) {
            throw new IllegalStateException("Illegal account status transition " + status + " → " + target);
        }
        return switch (target) {
            case ACTIVE, RESTRICTED, SUSPENDED, BANNED ->
                new Account(id, target, createdAt, now, Optional.empty(), Optional.empty(), version + 1);
            case DELETION_PENDING ->
                new Account(
                        id,
                        AccountStatus.DELETION_PENDING,
                        createdAt,
                        now,
                        Optional.of(now),
                        Optional.empty(),
                        version + 1);
            case DELETED ->
                new Account(
                        id,
                        AccountStatus.DELETED,
                        createdAt,
                        now,
                        deletionRequestedAt.or(() -> Optional.of(now)),
                        Optional.of(now),
                        version + 1);
        };
    }

    public Account restrict(Instant now) {
        return transitionTo(AccountStatus.RESTRICTED, now);
    }

    public Account suspend(Instant now) {
        return transitionTo(AccountStatus.SUSPENDED, now);
    }

    public Account ban(Instant now) {
        return transitionTo(AccountStatus.BANNED, now);
    }

    public Account requestDeletion(Instant now) {
        return transitionTo(AccountStatus.DELETION_PENDING, now);
    }

    public Account completeDeletion(Instant now) {
        return transitionTo(AccountStatus.DELETED, now);
    }

    /** Restore from DELETION_PENDING or SUSPENDED/RESTRICTED to ACTIVE when allowed. */
    public Account reactivate(Instant now) {
        return transitionTo(AccountStatus.ACTIVE, now);
    }
}
