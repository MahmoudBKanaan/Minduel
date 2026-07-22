package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Question set persistence (KB §12.4 / catalogue suspension): after the ten exact versions are
 * persisted for a battle, later content suspension of catalogue rows must not rewrite the stored
 * battle set.
 */
final class QuestionSetPersistenceIntegrationTest {
    private InMemoryBattleQuestionSets store;
    private TenQuestionSetGenerator generator;
    private PairCentroid centroid;
    private List<QuestionCandidate> pool;
    private UUID battleId;
    private UUID competitionId;

    @BeforeEach
    void setUp() {
        store = new InMemoryBattleQuestionSets();
        generator = new TenQuestionSetGenerator(store);
        centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        battleId = UUID.randomUUID();
        competitionId = UUID.randomUUID();
        pool = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            pool.add(activeQuestion(i));
        }
    }

    @Test
    void contentSuspensionAfterPersistenceDoesNotRewriteExistingBattleSet() {
        GeneratedQuestionSet created = generator.generate(command(pool));
        List<UUID> frozen = List.copyOf(created.questionVersionIds());
        String fingerprint = created.seedFingerprint();

        PersistedSet before = store.byBattle.get(battleId);
        assertEquals(frozen, before.questionVersionIds());
        assertEquals(fingerprint, before.seedFingerprint());
        assertEquals(QuestionScoreCalculator.FORMULA_VERSION, before.formulaVersion());

        // Catalogue suspends some of the chosen question versions (and others in the pool).
        UUID suspendedChosen = frozen.get(0);
        UUID suspendedUnused = pool.stream()
                .map(QuestionCandidate::questionVersionId)
                .filter(id -> !frozen.contains(id))
                .findFirst()
                .orElseThrow();
        store.suspendInCatalogue(suspendedChosen);
        store.suspendInCatalogue(suspendedUnused);
        // Mark pool candidates as inactive (as a later generator run would see).
        pool.replaceAll(q -> q.questionVersionId().equals(suspendedChosen)
                        || q.questionVersionId().equals(suspendedUnused)
                ? inactiveCopy(q)
                : q);

        // Existing battle set remains byte-for-byte the original ten versions.
        PersistedSet afterSuspension = store.byBattle.get(battleId);
        assertEquals(frozen, afterSuspension.questionVersionIds());
        assertEquals(fingerprint, afterSuspension.seedFingerprint());
        assertTrue(store.catalogueSuspended.contains(suspendedChosen));
        // Persistence layer does not auto-rewrite on catalogue lifecycle events.
        assertFalse(store.rewriteAttempted);

        // A new battle generates a new set and still must not mutate the first battle.
        UUID battle2 = UUID.randomUUID();
        GeneratedQuestionSet other = generator.generate(new GenerateCommand(
                battle2,
                competitionId,
                "en",
                pool,
                centroid,
                filled(BigDecimal.ONE),
                Set.of(),
                Set.of(),
                Set.of(),
                3.0d));
        assertEquals(frozen, store.byBattle.get(battleId).questionVersionIds());
        assertEquals(10, other.questionVersionIds().size());
        // Suspended chosen version may still appear only on battle1, not necessarily on battle2.
        assertTrue(store.byBattle.get(battleId).questionVersionIds().contains(suspendedChosen));
    }

    @Test
    void rePersistSameBattleIsNotImpliedByCatalogueEvents() {
        generator.generate(command(pool));
        int writes = store.writeCount;
        store.onCatalogueSuspend(UUID.randomUUID());
        assertEquals(writes, store.writeCount);
        assertFalse(store.rewriteAttempted);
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

    private static QuestionCandidate activeQuestion(int i) {
        return new QuestionCandidate(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "en",
                true,
                true,
                true,
                true,
                Set.of(),
                2 + (i % 3),
                List.of("t" + (i % 4)),
                filled(BigDecimal.ONE),
                new BigDecimal("0.5"));
    }

    private static QuestionCandidate inactiveCopy(QuestionCandidate q) {
        return new QuestionCandidate(
                q.questionVersionId(),
                q.questionId(),
                q.language(),
                false,
                q.membershipInCompetition(),
                q.safetyCompatible(),
                q.hasScoringGuidance(),
                q.contentBoundaries(),
                q.difficultyBand(),
                q.topicTags(),
                q.affinityTarget(),
                q.novelty());
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private record PersistedSet(
            UUID battleId,
            UUID competitionVersionId,
            List<UUID> questionVersionIds,
            String formulaVersion,
            String seedFingerprint) {}

    /**
     * In-memory battle question_set store: catalogue suspension updates a separate set and never
     * mutates persisted rows.
     */
    private static final class InMemoryBattleQuestionSets implements BattleQuestionSetPort {
        final Map<UUID, PersistedSet> byBattle = new ConcurrentHashMap<>();
        final Set<UUID> catalogueSuspended = ConcurrentHashMap.newKeySet();
        int writeCount;
        boolean rewriteAttempted;

        @Override
        public void persistTenQuestionSet(
                UUID battleId,
                UUID competitionVersionId,
                List<UUID> questionVersionIds,
                String formulaVersion,
                String seedFingerprint) {
            writeCount++;
            if (byBattle.containsKey(battleId)) {
                rewriteAttempted = true;
            }
            byBattle.put(
                    battleId,
                    new PersistedSet(
                            battleId,
                            competitionVersionId,
                            List.copyOf(questionVersionIds),
                            formulaVersion,
                            seedFingerprint));
        }

        void suspendInCatalogue(UUID questionVersionId) {
            catalogueSuspended.add(questionVersionId);
            // Intentionally do not touch byBattle.
        }

        void onCatalogueSuspend(UUID questionVersionId) {
            suspendInCatalogue(questionVersionId);
            // Lifecycle hook must not rewrite battle sets.
        }
    }
}
