package com.minduel.battle.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Participant-owned battle seat and the immutable public identity snapshot used for that battle. */
public record BattleParticipant(
        UUID id,
        UUID battleId,
        UUID accountId,
        String seat,
        String publicAliasSnapshot,
        UUID avatarSnapshot,
        boolean connected,
        Instant joinedAt,
        Instant leftAt) {
    private static final Set<String> SEATS = Set.of("A", "B");

    public BattleParticipant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(seat, "seat");
        Objects.requireNonNull(publicAliasSnapshot, "publicAliasSnapshot");
        Objects.requireNonNull(avatarSnapshot, "avatarSnapshot");
        Objects.requireNonNull(joinedAt, "joinedAt");
        if (!SEATS.contains(seat)) {
            throw new IllegalArgumentException("seat must be A or B");
        }
        if (publicAliasSnapshot.isBlank() || publicAliasSnapshot.length() > 120) {
            throw new IllegalArgumentException("publicAliasSnapshot must contain 1..120 characters");
        }
        if (leftAt != null && leftAt.isBefore(joinedAt)) {
            throw new IllegalArgumentException("leftAt cannot precede joinedAt");
        }
        if (leftAt != null && connected) {
            throw new IllegalArgumentException("a participant that left cannot remain connected");
        }
    }
}
