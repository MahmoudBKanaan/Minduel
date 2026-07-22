package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.domain.QueueMode;
import com.minduel.matchmaking.domain.QueuePartition;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Partition key construction (KB §11.1): language, mode, competition/RANDOM, protocol tier, region.
 */
final class QueuePartitionTest {

    @Test
    void constructsRandomPartitionKeyWithLanguageModeProtocolAndRegion() {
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
    void constructsArabicRandomPartitionWithoutMixingLanguages() {
        QueuePartition en = QueuePartition.random("en", "v1", "global");
        QueuePartition ar = QueuePartition.random("ar", "v1", "global");
        assertEquals("queue:ar:RANDOM:RANDOM:v1:global", ar.key());
        assertNotEquals(en, ar);
        assertTrue(ar.sameLanguage("AR"));
        assertFalse(ar.sameLanguage("en"));
    }

    @Test
    void constructsCompetitionPartitionWithExactVersionId() {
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
        assertFalse(partition.isRandom());
    }

    @Test
    void protocolTierIsPartOfPartitionKey() {
        QueuePartition a = QueuePartition.random("en", "v1", "global");
        QueuePartition b = QueuePartition.random("en", "webrtc-v1", "global");
        assertEquals("queue:en:RANDOM:RANDOM:v1:global", a.key());
        assertEquals("queue:en:RANDOM:RANDOM:webrtc-v1:global", b.key());
        assertNotEquals(a, b);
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
    void parseKeyRoundTripsLanguageModeCompetitionProtocolAndRegion() {
        UUID id = UUID.randomUUID();
        QueuePartition original = QueuePartition.competition("en", id, "tier-a", "us-east");
        QueuePartition parsed = QueuePartition.parseKey(original.key());
        assertEquals(original, parsed);
        assertEquals(original.language(), parsed.language());
        assertEquals(original.mode(), parsed.mode());
        assertEquals(original.competitionVersionId(), parsed.competitionVersionId());
        assertEquals(original.protocolTier(), parsed.protocolTier());
        assertEquals(original.regionGroup(), parsed.regionGroup());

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
    }
}
