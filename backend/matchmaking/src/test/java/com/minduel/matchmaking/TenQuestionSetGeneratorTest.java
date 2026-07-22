package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.PairCentroidCalculator;
import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import com.minduel.matchmaking.application.QuestionCandidate;
import com.minduel.matchmaking.application.QuestionScoreCalculator;
import com.minduel.matchmaking.application.TenQuestionSetGenerator;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GenerateCommand;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GeneratedQuestionSet;
import com.minduel.matchmaking.application.port.BattleQuestionSetPort;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ten-question set generation (KB §12.4): exactly ten, deterministic fixed seed, diversity, no
 * duplicates.
 */
final class TenQuestionSetGeneratorTest {
    private RecordingPersistence persistence;
    private PairCentroid centroid;
    private UUID battleId;
    private UUID competitionId;
    private List<QuestionCandidate> pool;

    @BeforeEach
    void setUp() {
        persistence = new RecordingPersistence();
        centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE), filled(BigDecimal.ONE), filled(BigDecimal.ONE), filled(BigDecimal.ONE));
        battleId = UUID.randomUUID();
        competitionId = UUID.randomUUID();
        pool = diversePool(24);
    }

    @Test
    void selectsExactlyTenUniqueQuestionVersions() {
        TenQuestionSetGenerator generator = new TenQuestionSetGenerator(persistence);
        GeneratedQuestionSet set = generator.generate(command(pool));

        assertEquals(10, set.questionVersionIds().size());
        assertEquals(10, set.questions().size());
        assertEquals(10, new HashSet<>(set.questionVersionIds()).size());
        assertEquals(
                10,
                new HashSet<>(set.questions().stream()
                                .map(QuestionCandidate::questionId)
                                .toList())
                        .size());
        assertEquals(QuestionScoreCalculator.FORMULA_VERSION, set.formulaVersion());
        assertEquals(10, persistence.versions.size());
    }

    @Test
    void fixedSeedIsDeterministicAcrossRuns() {
        byte[] seed = new byte[32];
        Arrays.fill(seed, (byte) 7);

        TenQuestionSetGenerator generator = new TenQuestionSetGenerator(persistence, new SecureRandom(seed));
        // Use explicit protected seed path for true determinism (SecureRandom ctor seed is algorithm-specific).
        GeneratedQuestionSet first = generator.generateWithProtectedSeed(command(pool), seed, true);
        GeneratedQuestionSet second = generator.generateWithProtectedSeed(command(pool), seed, false);

        assertEquals(first.questionVersionIds(), second.questionVersionIds());
        assertEquals(first.seedFingerprint(), second.seedFingerprint());
        assertEquals(TenQuestionSetGenerator.sha256Hex(seed), first.seedFingerprint());
    }

    @Test
    void differentSeedsCanProduceDifferentOrdersWhenTiesExist() {
        byte[] seedA = new byte[32];
        byte[] seedB = new byte[32];
        Arrays.fill(seedA, (byte) 1);
        Arrays.fill(seedB, (byte) 2);

        TenQuestionSetGenerator generator = new TenQuestionSetGenerator(persistence);
        GeneratedQuestionSet a = generator.generateWithProtectedSeed(command(pool), seedA, false);
        GeneratedQuestionSet b = generator.generateWithProtectedSeed(command(pool), seedB, false);

        assertEquals(10, a.questionVersionIds().size());
        assertEquals(10, b.questionVersionIds().size());
        // Fingerprints differ; sets may still overlap but should not always be identical order.
        assertTrue(!a.seedFingerprint().equals(b.seedFingerprint()));
    }

    @Test
    void promotesDifficultyAndTopicDiversityWhenPoolAllows() {
        TenQuestionSetGenerator generator = new TenQuestionSetGenerator(persistence);
        GeneratedQuestionSet set = generator.generate(command(pool));

        Set<Integer> difficulties = new HashSet<>();
        Set<String> topics = new HashSet<>();
        for (QuestionCandidate q : set.questions()) {
            difficulties.add(q.difficultyBand());
            topics.addAll(q.topicTags());
        }
        assertTrue(difficulties.size() >= 2, "expected multiple difficulty bands, got " + difficulties);
        assertTrue(topics.size() >= 2, "expected multiple topics, got " + topics);
    }

    @Test
    void noDuplicateVersionsOrQuestionIdsInPersistedSet() {
        TenQuestionSetGenerator generator = new TenQuestionSetGenerator(persistence);
        GeneratedQuestionSet set = generator.generate(command(pool));
        assertEquals(
                new HashSet<>(set.questionVersionIds()).size(),
                set.questionVersionIds().size());
        assertEquals(
                set.questions().stream()
                        .map(QuestionCandidate::questionId)
                        .distinct()
                        .count(),
                10);
        assertEquals(persistence.versions, set.questionVersionIds());
    }

    private GenerateCommand command(List<QuestionCandidate> candidates) {
        return new GenerateCommand(
                battleId,
                competitionId,
                "en",
                candidates,
                centroid,
                filled(BigDecimal.ONE),
                Set.of(),
                Set.of(),
                Set.of(),
                3.0d);
    }

    private static List<QuestionCandidate> diversePool(int n) {
        List<QuestionCandidate> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            BigDecimal[] target = filled(BigDecimal.ZERO);
            target[i % 32] = BigDecimal.ONE;
            list.add(new QuestionCandidate(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "en",
                    true,
                    true,
                    true,
                    true,
                    Set.of(),
                    1 + (i % 5),
                    List.of("topic-" + (i % 6), "facet-" + (i % 3)),
                    target,
                    new BigDecimal("0.4").add(new BigDecimal("0.02").multiply(BigDecimal.valueOf(i % 5)))));
        }
        return list;
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private static final class RecordingPersistence implements BattleQuestionSetPort {
        List<UUID> versions = List.of();

        @Override
        public void persistTenQuestionSet(
                UUID battleId,
                UUID competitionVersionId,
                List<UUID> questionVersionIds,
                String formulaVersion,
                String seedFingerprint) {
            versions = List.copyOf(questionVersionIds);
        }
    }
}
