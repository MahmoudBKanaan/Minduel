package com.minduel.profile.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BlockEdgeTest {
    private static final Instant NOW = Instant.parse("2026-07-23T16:00:00Z");

    @Test
    void modelsActiveDirectionalBlock() {
        UUID blocker = UUID.randomUUID();
        UUID blocked = UUID.randomUUID();
        BlockEdge edge = BlockEdge.createActive(
                UUID.randomUUID(), blocker, blocked, "BATTLE", UUID.randomUUID(), NOW);
        assertTrue(edge.isActive());
        assertTrue(edge.active());
        assertTrue(edge.blocks(blocker, blocked));
        assertFalse(edge.blocks(blocked, blocker));
        assertTrue(edge.removedAtOptional().isEmpty());
    }

    @Test
    void deliberateRemovalByBlockerDeactivatesEdge() {
        UUID blocker = UUID.randomUUID();
        UUID blocked = UUID.randomUUID();
        BlockEdge active = BlockEdge.createActive(
                UUID.randomUUID(), blocker, blocked, "REPORT", null, NOW);
        BlockEdge removed = active.remove(blocker, NOW.plusSeconds(10));
        assertFalse(removed.isActive());
        assertEquals(NOW.plusSeconds(10), removed.removedAt());
        assertFalse(removed.blocks(blocker, blocked));
    }

    @Test
    void onlyBlockerMayRemoveAndSelfBlockIsForbidden() {
        UUID blocker = UUID.randomUUID();
        UUID blocked = UUID.randomUUID();
        BlockEdge edge = BlockEdge.createActive(
                UUID.randomUUID(), blocker, blocked, "HISTORY", null, NOW);
        assertThrows(IllegalArgumentException.class, () -> edge.remove(blocked, NOW.plusSeconds(1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> BlockEdge.createActive(UUID.randomUUID(), blocker, blocker, "BATTLE", null, NOW));
        BlockEdge alreadyRemoved = edge.remove(blocker, NOW.plusSeconds(5));
        assertSame(alreadyRemoved, alreadyRemoved.remove(blocker, NOW.plusSeconds(20)));
    }
}
