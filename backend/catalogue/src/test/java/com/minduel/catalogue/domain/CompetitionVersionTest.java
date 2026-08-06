package com.minduel.catalogue.domain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CompetitionVersionTest {
    private static final Instant NOW = Instant.parse("2026-07-31T10:00:00Z");
    private static final String HASH = "c".repeat(64);

    @Test
    void modelsLanguageVectorDifficultyDurationWarningsSafetyAuthorApproverAndHash() {
        UUID id = UUID.randomUUID();
        UUID competitionId = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        float[] vector = zeroVector();
        vector[0] = -1f;
        vector[31] = 1f;

        CompetitionVersion version = new CompetitionVersion(
                id,
                competitionId,
                2,
                "en",
                "DRAFT",
                "MEDIUM",
                15,
                List.of("mild-disagreement", "time-pressure"),
                "STANDARD",
                vector,
                "affinity-v1",
                HASH,
                author,
                null,
                null);

        assertEquals(id, version.id());
        assertEquals("en", version.language());
        assertEquals(ContentLifecycle.DRAFT, version.stage());
        assertEquals("MEDIUM", version.difficulty());
        assertEquals(15, version.durationMinutes());
        assertEquals(List.of("mild-disagreement", "time-pressure"), version.contentWarnings());
        assertEquals("STANDARD", version.safetyClass());
        assertTrue(version.hasAffinityVector());
        assertArrayEquals(vector, version.affinityVector());
        assertEquals("affinity-v1", version.algorithmVersion());
        assertEquals(HASH, version.contentHash());
        assertEquals(author, version.authorId());
        assertNull(version.approverId());

        CompetitionVersion approved =
                version.transitionTo(ContentLifecycle.IN_REVIEW).approve(approver);
        assertEquals(ContentLifecycle.APPROVED, approved.stage());
        assertEquals(approver, approved.approverId());

        CompetitionVersion active = approved.activate(NOW);
        assertEquals(ContentLifecycle.ACTIVE, active.stage());
        assertEquals(NOW, active.activatedAt());
        assertTrue(active.stage().isServable());
    }

    @Test
    void rejectsSelfApprovalAndInvalidLanguageOrHash() {
        UUID author = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompetitionVersion(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        "en",
                        "DRAFT",
                        "EASY",
                        10,
                        List.of(),
                        "STANDARD",
                        null,
                        null,
                        HASH,
                        author,
                        author,
                        null));
        assertThrows(
                IllegalArgumentException.class,
                () -> CompetitionVersion.identity(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        "fr",
                        "DRAFT",
                        "EASY",
                        10,
                        "STANDARD",
                        HASH,
                        author,
                        null,
                        null));
        assertThrows(
                IllegalArgumentException.class,
                () -> CompetitionVersion.identity(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        "en",
                        "DRAFT",
                        "EASY",
                        10,
                        "STANDARD",
                        "not-a-hash",
                        author,
                        null,
                        null));
    }

    @Test
    void activationRequiresApproverAndVector() {
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        CompetitionVersion draft = CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "ar",
                "DRAFT",
                "HARD",
                20,
                "STANDARD",
                HASH,
                author,
                null,
                null);
        CompetitionVersion approved =
                draft.transitionTo(ContentLifecycle.IN_REVIEW).approve(approver);
        assertThrows(IllegalStateException.class, () -> approved.activate(NOW));

        CompetitionVector vector = new CompetitionVector(approved.id(), zeroVector(), "affinity-v1");
        CompetitionVersion withVector = CompetitionVersion.withVectorAndWarnings(approved, List.of("debate"), vector);
        CompetitionVersion active = withVector.activate(NOW);
        assertEquals(ContentLifecycle.ACTIVE, active.stage());
        assertEquals(List.of("debate"), active.contentWarnings());
    }

    @Test
    void suspendAndRetireFollowLifecycleMatrix() {
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        float[] values = zeroVector();
        CompetitionVersion active = new CompetitionVersion(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "ACTIVE",
                "MEDIUM",
                10,
                List.of(),
                "STANDARD",
                values,
                "affinity-v1",
                HASH,
                author,
                approver,
                NOW);
        assertEquals(ContentLifecycle.SUSPENDED, active.suspend().stage());
        assertEquals(ContentLifecycle.RETIRED, active.retire().stage());
        assertFalse(active.suspend().stage().isServable());
    }

    @Test
    void affinityVectorIsDefensivelyCopied() {
        float[] values = zeroVector();
        CompetitionVersion version = new CompetitionVersion(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                10,
                List.of(),
                "STANDARD",
                values,
                "affinity-v1",
                HASH,
                UUID.randomUUID(),
                null,
                null);
        values[0] = 0.9f;
        assertEquals(0f, version.affinityVector()[0]);
        float[] exposed = version.affinityVector();
        exposed[0] = 0.5f;
        assertEquals(0f, version.affinityVector()[0]);
    }

    private static float[] zeroVector() {
        float[] values = new float[32];
        Arrays.fill(values, 0f);
        return values;
    }
}
