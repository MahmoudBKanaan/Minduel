package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.ClientSafeSet;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GenerateCommand;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GeneratedQuestionSet;
import com.minduel.matchmaking.application.port.BattleQuestionSetPort;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class TenQuestionSetGeneratorTest {
    private RecordingPersistence persistence;
    private TenQuestionSetGenerator generator;
    private PairCentroid centroid;
    private UUID battleId;
    private UUID competitionId;

    @BeforeEach
    void setUp() {
        persistence = new RecordingPersistence();
        generator = new TenQuestionSetGenerator(persistence);
        centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        battleId = UUID.randomUUID();
        competitionId = UUID.randomUUID();
    }

    @Test
    void selectsExactlyTenUniqueVersionsAndPersistsBeforeRoundOne() {
        List<QuestionCandidate> pool = pool(15);
        GeneratedQuestionSet set = generator.generate(command(pool, Set.of()));

        assertEquals(10, set.questionVersionIds().size());
        assertEquals(10, set.questions().size());
        assertEquals(10, new HashSet<>(set.questionVersionIds()).size());
        assertEquals(QuestionScoreCalculator.FORMULA_VERSION, set.formulaVersion());
        assertEquals(64, set.seedFingerprint().length()); // sha-256 hex
        assertEquals(32, set.protectedSeed().length);

        assertEquals(battleId, persistence.lastBattleId.get());
        assertEquals(competitionId, persistence.lastCompetitionId.get());
        assertEquals(10, persistence.lastVersions.get().size());
        assertEquals(set.seedFingerprint(), persistence.lastFingerprint.get());
        assertEquals(QuestionScoreCalculator.FORMULA_VERSION, persistence.lastFormula.get());
    }

    @Test
    void clientSafeViewNeverIncludesRawSeed() {
        GeneratedQuestionSet set = generator.generate(command(pool(12), Set.of()));
        ClientSafeSet client = set.toClientSafe();
        assertEquals(10, client.questionVersionIds().size());
        assertTrue(
                java.util.Arrays.stream(ClientSafeSet.class.getRecordComponents())
                        .noneMatch(c -> c.getName().toLowerCase().contains("seed")
                                && !c.getName().equals("seedFingerprint")));
        assertNotEquals(
                Hexish(set.protectedSeed()),
                client.seedFingerprint()); // fingerprint is hash, not raw
    }

    @Test
    void balancesAcrossDifficultyAndTopicsWhenPoolAllows() {
        List<QuestionCandidate> pool = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            pool.add(question(
                    filled(BigDecimal.ONE),
                    1 + (i % 5),
                    List.of("topic-" + (i % 7)),
                    "0.5"));
        }
        GeneratedQuestionSet set = generator.generate(command(pool, Set.of()));
        Set<Integer> difficulties = new HashSet<>();
        Set<String> topics = new HashSet<>();
        for (QuestionCandidate q : set.questions()) {
            difficulties.add(q.difficultyBand());
            topics.addAll(q.topicTags());
        }
        assertTrue(difficulties.size() >= 2);
        assertTrue(topics.size() >= 2);
    }

    @Test
    void failsWhenFewerThanTenEligible() {
        assertThrows(
                IllegalStateException.class,
                () -> generator.generate(command(pool(5), Set.of())));
    }

    @Test
    void appliesRecentExposureWhenEnoughAlternativesExist() {
        List<QuestionCandidate> pool = pool(15);
        UUID recentId = pool.get(0).questionId();
        GeneratedQuestionSet set = generator.generate(command(pool, Set.of(recentId)));
        // With 14 alternatives after excluding one recent, recent should usually be excluded.
        long recentCount = set.questions().stream()
                .filter(q -> q.questionId().equals(recentId))
                .count();
        assertEquals(0, recentCount);
    }

    private GenerateCommand command(List<QuestionCandidate> pool, Set<UUID> recent) {
        return new GenerateCommand(
                battleId,
                competitionId,
                "en",
                pool,
                centroid,
                filled(BigDecimal.ONE),
                Set.of(),
                Set.of(),
                recent,
                3.0d);
    }

    private static List<QuestionCandidate> pool(int n) {
        List<QuestionCandidate> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(question(filled(BigDecimal.ONE), 2 + (i % 3), List.of("t" + (i % 4)), "0.6"));
        }
        return list;
    }

    private static QuestionCandidate question(
            BigDecimal[] target, int difficulty, List<String> tags, String novelty) {
        return new QuestionCandidate(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "en",
                true,
                true,
                true,
                true,
                Set.of(),
                difficulty,
                tags,
                target,
                new BigDecimal(novelty));
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private static String Hexish(byte[] bytes) {
        return java.util.HexFormat.of().formatHex(bytes);
    }

    private static final class RecordingPersistence implements BattleQuestionSetPort {
        final AtomicReference<UUID> lastBattleId = new AtomicReference<>();
        final AtomicReference<UUID> lastCompetitionId = new AtomicReference<>();
        final AtomicReference<List<UUID>> lastVersions = new AtomicReference<>();
        final AtomicReference<String> lastFormula = new AtomicReference<>();
        final AtomicReference<String> lastFingerprint = new AtomicReference<>();

        @Override
        public void persistTenQuestionSet(
                UUID battleId,
                UUID competitionVersionId,
                List<UUID> questionVersionIds,
                String formulaVersion,
                String seedFingerprint) {
            lastBattleId.set(battleId);
            lastCompetitionId.set(competitionVersionId);
            lastVersions.set(List.copyOf(questionVersionIds));
            lastFormula.set(formulaVersion);
            lastFingerprint.set(seedFingerprint);
        }
    }
}
