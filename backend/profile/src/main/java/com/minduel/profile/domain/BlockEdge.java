package com.minduel.profile.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Directional participant block (KB safety). Models an active block and deliberate removal; blocks
 * are not symmetric — only the blocker may remove their own edge.
 */
public record BlockEdge(
        UUID id,
        UUID blockerAccountId,
        UUID blockedAccountId,
        String contextType,
        UUID contextId,
        Instant createdAt,
        Instant removedAt) {
    public BlockEdge {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(blockerAccountId, "blockerAccountId");
        Objects.requireNonNull(blockedAccountId, "blockedAccountId");
        if (blockerAccountId.equals(blockedAccountId)) {
            throw new IllegalArgumentException("blocker and blocked accounts must differ");
        }
        contextType = Objects.requireNonNull(contextType, "contextType").trim();
        if (!contextType.equals("BATTLE")
                && !contextType.equals("REPORT")
                && !contextType.equals("HISTORY")) {
            throw new IllegalArgumentException("unsupported block contextType");
        }
        Objects.requireNonNull(createdAt, "createdAt");
        if (removedAt != null && removedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("removedAt must not precede createdAt");
        }
    }

    /** Creates a new active directional block. */
    public static BlockEdge createActive(
            UUID id,
            UUID blockerAccountId,
            UUID blockedAccountId,
            String contextType,
            UUID contextId,
            Instant createdAt) {
        return new BlockEdge(
                id, blockerAccountId, blockedAccountId, contextType, contextId, createdAt, null);
    }

    public boolean active() {
        return removedAt == null;
    }

    public boolean isActive() {
        return active();
    }

    public Optional<Instant> removedAtOptional() {
        return Optional.ofNullable(removedAt);
    }

    /**
     * Deliberate removal by the blocker. Idempotent if already removed at the same or earlier
     * instant; rejects removal by a different account.
     */
    public BlockEdge remove(UUID actingBlockerAccountId, Instant removedAt) {
        Objects.requireNonNull(actingBlockerAccountId, "actingBlockerAccountId");
        Objects.requireNonNull(removedAt, "removedAt");
        if (!blockerAccountId.equals(actingBlockerAccountId)) {
            throw new IllegalArgumentException("only the blocker may remove this edge");
        }
        if (!active()) {
            return this;
        }
        if (removedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("removedAt must not precede createdAt");
        }
        return new BlockEdge(
                id, blockerAccountId, blockedAccountId, contextType, contextId, createdAt, removedAt);
    }

    public boolean blocks(UUID viewerAccountId, UUID otherAccountId) {
        return active()
                && blockerAccountId.equals(viewerAccountId)
                && blockedAccountId.equals(otherAccountId);
    }
}
