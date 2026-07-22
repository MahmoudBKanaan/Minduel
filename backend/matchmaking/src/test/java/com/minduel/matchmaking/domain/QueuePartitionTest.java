package com.minduel.matchmaking.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

final class QueuePartitionTest {

    @Test
    void constructsRandomPartitionKey() {
        QueuePartition partition = QueuePartition.random("en", "proto-v1", "eu-west");
        assertEquals(QueueMode.RANDOM, partition.mode());
        assertEquals("en", partition.language());
        assertNull(partition.competitionVersionId());
        assertEquals("proto-v1", partition.protocolTier());
        assertEquals("eu-west", partition.regionGroup());
        assertEquals("queue:en:RANDOM:RANDOM:proto-v1:eu-west", partition.key());
        assertTrue(partition.isRandom());
        assertFalse(partition.isCompetition());
    }

    @Test
    void constructsCompetitionPartitionWithVersionId() {
        UUID competitionVersionId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        QueuePartition partition =
                QueuePartition.competition("ar", competitionVersionId, "proto-v2", "mena-1");
        assertEquals(QueueMode.COMPETITION, partition.mode());
        assertEquals("ar", partition.language());
        assertEquals(competitionVersionId, partition.competitionVersionId());
        assertEquals(
                "queue:ar:COMPETITION:11111111-1111-1111-1111-111111111111:proto-v2:mena-1",
                partition.key());
        assertTrue(partition.isCompetition());
    }

    @Test
    void rejectsInvalidLanguageModeMixingAndTokens() {
        assertThrows(
                IllegalArgumentException.class,
                () -> QueuePartition.random("fr", "proto-v1", "eu-west"));
        assertThrows(
                IllegalArgumentException.class,
                () -> QueuePartition.of("en", QueueMode.RANDOM, UUID.randomUUID(), "p", "r"));
        assertThrows(
                IllegalArgumentException.class,
                () -> QueuePartition.of("en", QueueMode.COMPETITION, null, "p", "r"));
        assertThrows(
                IllegalArgumentException.class,
                () -> QueuePartition.random("en", "bad tier", "eu"));
        assertThrows(
                IllegalArgumentException.class,
                () -> QueuePartition.random("en", "proto", "region/../x"));
    }

    @Test
    void parseKeyRoundTripsAndRejectsMalformed() {
        UUID id = UUID.randomUUID();
        QueuePartition original = QueuePartition.competition("en", id, "tier-a", "us-east");
        QueuePartition parsed = QueuePartition.parseKey(original.key());
        assertEquals(original, parsed);
        assertEquals(original.key(), parsed.key());

        assertThrows(IllegalArgumentException.class, () -> QueuePartition.parseKey("queue:en:RANDOM"));
        assertThrows(
                IllegalArgumentException.class,
                () -> QueuePartition.parseKey("queue:en:RANDOM:NOT-RANDOM:t:r"));
    }

    @Test
    void partitionsDifferByLanguageModeVersionTierOrRegion() {
        QueuePartition base = QueuePartition.random("en", "t1", "r1");
        assertNotEquals(base, QueuePartition.random("ar", "t1", "r1"));
        assertNotEquals(base, QueuePartition.competition("en", UUID.randomUUID(), "t1", "r1"));
        assertNotEquals(base, QueuePartition.random("en", "t2", "r1"));
        assertNotEquals(base, QueuePartition.random("en", "t1", "r2"));
        assertTrue(base.sameLanguage("EN"));
        assertFalse(base.sameLanguage("ar"));
    }
}
