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

final class QuestionVersionTest {
    private static final Instant NOW = Instant.parse("2026-07-31T11:00:00Z");
    private static final String HASH = "d".repeat(64);
    private static final String GUIDANCE = "Score clarity, relevance and fairness of the peer answer.";

    @Test
    void modelsLanguageWordingGuidanceTagsAffinityDifficultySafetySourceLicenceAndApprovals() {
        UUID id = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        float[] target = zeroTarget();
        target[2] = 0.5f;

        QuestionVersion version = new QuestionVersion(
                id,
                questionId,
                3,
                "en",
                "DRAFT",
                "What is the strongest argument for your position?",
                GUIDANCE,
                List.of("debate", "reasoning"),
                target,
                false,
                "affinity-v1",
                "MEDIUM",
                "STANDARD",
                "curated-source-v1",
                "internal-licence-v1",
                HASH,
                author,
                null,
                null);

        assertEquals("en", version.language());
        assertEquals("What is the strongest argument for your position?", version.wording());
        assertEquals(GUIDANCE, version.scoringGuidance());
        assertEquals(List.of("debate", "reasoning"), version.tags());
        assertTrue(version.hasAffinityTarget());
        assertFalse(version.neutralAffinityTarget());
        assertArrayEquals(target, version.affinityTarget());
        assertEquals("MEDIUM", version.difficulty());
        assertEquals("STANDARD", version.safetyClass());
        assertEquals("curated-source-v1", version.sourceRef());
        assertEquals("internal-licence-v1", version.licenceRef());
        assertEquals(HASH, version.contentHash());
        assertEquals(author, version.authorId());
        assertNull(version.approverId());

        QuestionVersion approved =
                version.transitionTo(ContentLifecycle.IN_REVIEW).approve(approver);
        assertEquals(ContentLifecycle.APPROVED, approved.stage());
        QuestionVersion active = approved.activate(NOW);
        assertEquals(ContentLifecycle.ACTIVE, active.stage());
        assertEquals(approver, active.approverId());
        assertEquals(NOW, active.activatedAt());
    }

    @Test
    void supportsNeutralAffinityTargetAndArabicLanguage() {
        UUID author = UUID.randomUUID();
        QuestionVersion version = new QuestionVersion(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "ar",
                "DRAFT",
                "ما أقوى حجة لديك؟",
                "قيّم الوضوح والملاءمة.",
                List.of("نقاش"),
                null,
                true,
                "affinity-v1",
                "EASY",
                "STANDARD",
                "source-ar",
                "licence-ar",
                HASH,
                author,
                null,
                null);
        assertEquals("ar", version.language());
        assertTrue(version.neutralAffinityTarget());
        assertNull(version.affinityTarget());
        QuestionVersion active = version.transitionTo(ContentLifecycle.IN_REVIEW)
                .approve(UUID.randomUUID())
                .activate(NOW);
        assertTrue(active.stage().isServable());
    }

    @Test
    void rejectsHtmlWordingSelfApprovalAndInvalidHash() {
        UUID author = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> new QuestionVersion(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        "en",
                        "DRAFT",
                        "<script>x</script>",
                        GUIDANCE,
                        List.of(),
                        null,
                        true,
                        "affinity-v1",
                        "MEDIUM",
                        "STANDARD",
                        "src",
                        "lic",
                        HASH,
                        author,
                        null,
                        null));
        assertThrows(
                IllegalArgumentException.class,
                () -> QuestionVersion.identity(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        "en",
                        "DRAFT",
                        "MEDIUM",
                        "STANDARD",
                        GUIDANCE,
                        "src",
                        "lic",
                        HASH,
                        author,
                        author,
                        null));
    }

    @Test
    void withLocalisationAndTargetAssemblesServableAggregate() {
        UUID id = UUID.randomUUID();
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        QuestionVersion base = QuestionVersion.identity(
                id,
                UUID.randomUUID(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                "STANDARD",
                GUIDANCE,
                "src",
                "lic",
                HASH,
                author,
                null,
                null);
        QuestionLocalisation loc = new QuestionLocalisation(
                id, "Is novelty more valuable than certainty here?", null, List.of("curiosity"));
        QuestionAffinityTarget target = new QuestionAffinityTarget(id, zeroTarget(), false, "affinity-v1");
        QuestionVersion assembled = QuestionVersion.withLocalisationAndTarget(base, loc, target);
        assertEquals("Is novelty more valuable than certainty here?", assembled.wording());
        assertEquals(List.of("curiosity"), assembled.tags());
        assertTrue(assembled.hasAffinityTarget());
        QuestionVersion active = assembled
                .transitionTo(ContentLifecycle.IN_REVIEW)
                .approve(approver)
                .activate(NOW);
        assertEquals(ContentLifecycle.ACTIVE, active.stage());
    }

    @Test
    void suspendAndRetireFromActive() {
        UUID author = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        QuestionVersion active = new QuestionVersion(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "ACTIVE",
                "Prompt?",
                GUIDANCE,
                List.of("tag"),
                zeroTarget(),
                false,
                "affinity-v1",
                "MEDIUM",
                "STANDARD",
                "src",
                "lic",
                HASH,
                author,
                approver,
                NOW);
        assertEquals(ContentLifecycle.SUSPENDED, active.suspend().stage());
        assertEquals(ContentLifecycle.RETIRED, active.retire().stage());
        assertFalse(active.suspend().stage().isServable());
    }

    @Test
    void rejectsNeutralTargetWithValues() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new QuestionVersion(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        "en",
                        "DRAFT",
                        "Prompt?",
                        GUIDANCE,
                        List.of(),
                        zeroTarget(),
                        true,
                        "affinity-v1",
                        "MEDIUM",
                        "STANDARD",
                        "src",
                        "lic",
                        HASH,
                        UUID.randomUUID(),
                        null,
                        null));
    }

    private static float[] zeroTarget() {
        float[] values = new float[32];
        Arrays.fill(values, 0f);
        return values;
    }
}
