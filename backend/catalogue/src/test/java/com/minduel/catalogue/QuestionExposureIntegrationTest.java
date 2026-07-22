package com.minduel.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.ActorContext;
import com.minduel.catalogue.application.ObjectForbiddenException;
import com.minduel.catalogue.application.RecordQuestionExposureUseCase;
import com.minduel.catalogue.application.RecordQuestionExposureUseCase.RecordExposureCommand;
import com.minduel.catalogue.application.port.RoundExistencePort;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionExposure;
import com.minduel.catalogue.domain.QuestionExposureRepository;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Question exposure integration (KB BR-015): recent-exposure filtering and sufficient-alternative
 * fallback when selecting the next prompt.
 */
final class QuestionExposureIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-08-01T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "c".repeat(64);

    private InMemoryExposures exposures;
    private InMemoryQuestions questions;
    private FakeRounds rounds;
    private RecordQuestionExposureUseCase useCase;
    private UUID accountId;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        exposures = new InMemoryExposures();
        questions = new InMemoryQuestions();
        rounds = new FakeRounds();
        useCase = new RecordQuestionExposureUseCase(exposures, questions, rounds, CLOCK);
        accountId = UUID.randomUUID();
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void recentFilteringExcludesRecentlySeenQuestions() {
        List<UUID> pool = seedPool(5);
        UUID seen = pool.get(0);
        UUID battleId = UUID.randomUUID();
        rounds.allow(battleId, seen);
        useCase.record(new RecordExposureCommand(accountId, seen, battleId), actor(accountId));

        Set<UUID> recent = useCase.recentExposedQuestionVersionIds(accountId, 50, Duration.ofDays(30));
        assertTrue(recent.contains(seen));
        assertEquals(1, recent.size());

        List<UUID> candidates = selectWithRecentFilter(pool, recent, /* requireAlternatives */ true);
        assertFalse(candidates.contains(seen));
        assertEquals(4, candidates.size());
    }

    @Test
    void sufficientAlternativeFallbackAllowsReuseOnlyWhenPoolTooSmall() {
        List<UUID> largePool = seedPool(6);
        UUID seenA = largePool.get(0);
        UUID seenB = largePool.get(1);
        recordSeen(seenA);
        recordSeen(seenB);

        Set<UUID> recent = useCase.recentExposedQuestionVersionIds(accountId);
        List<UUID> filtered = selectWithRecentFilter(largePool, recent, true);
        assertEquals(4, filtered.size());
        assertFalse(filtered.contains(seenA));
        assertFalse(filtered.contains(seenB));

        // Small pool: only two questions, both recently seen — fallback re-includes them when
        // alternatives are insufficient (KB: exclude when sufficient alternatives exist).
        List<UUID> tinyPool = List.of(seenA, seenB);
        List<UUID> fallback = selectWithRecentFilter(tinyPool, recent, true);
        assertEquals(2, fallback.size());
        assertTrue(fallback.contains(seenA));
        assertTrue(fallback.contains(seenB));
    }

    @Test
    void exposureOutsideWindowIsNotFiltered() {
        UUID oldQuestion = seedQuestion();
        UUID recentQuestion = seedQuestion();
        UUID oldBattle = UUID.randomUUID();
        UUID newBattle = UUID.randomUUID();
        rounds.allow(oldBattle, oldQuestion);
        rounds.allow(newBattle, recentQuestion);

        exposures.record(new QuestionExposure(
                UUID.randomUUID(),
                accountId,
                oldQuestion,
                oldBattle,
                NOW.minus(Duration.ofDays(45))));
        useCase.record(
                new RecordExposureCommand(accountId, recentQuestion, newBattle), actor(accountId));

        Set<UUID> recent = useCase.recentExposedQuestionVersionIds(accountId, 50, Duration.ofDays(30));
        assertFalse(recent.contains(oldQuestion));
        assertTrue(recent.contains(recentQuestion));

        List<UUID> pool = List.of(oldQuestion, recentQuestion);
        List<UUID> filtered = selectWithRecentFilter(pool, recent, true);
        assertTrue(filtered.contains(oldQuestion));
        assertFalse(filtered.contains(recentQuestion));
    }

    @Test
    void doesNotRecordBeforeRoundExistsAndSupportsIdempotentReplay() {
        UUID questionId = seedQuestion();
        UUID battleId = UUID.randomUUID();
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.record(
                        new RecordExposureCommand(accountId, questionId, battleId), actor(accountId)));
        assertTrue(exposures.rows.isEmpty());

        rounds.allow(battleId, questionId);
        var first = useCase.record(
                new RecordExposureCommand(accountId, questionId, battleId), actor(accountId));
        var second = useCase.record(
                new RecordExposureCommand(accountId, questionId, battleId), actor(accountId));
        assertTrue(first.created());
        assertFalse(second.created());
        assertEquals(1, exposures.rows.size());
    }

    /**
     * Selection helper encoding BR-015: prefer non-recent candidates; if filtering would leave the
     * pool empty (or below a minimum of one) while requireAlternatives is true, fall back to the
     * full pool.
     */
    static List<UUID> selectWithRecentFilter(
            List<UUID> pool, Set<UUID> recentExposed, boolean requireAlternatives) {
        List<UUID> filtered = pool.stream().filter(id -> !recentExposed.contains(id)).toList();
        if (filtered.isEmpty() && requireAlternatives && !pool.isEmpty()) {
            return List.copyOf(pool);
        }
        // Sufficient alternatives exist → keep exclusions.
        if (!filtered.isEmpty()) {
            return filtered;
        }
        return List.of();
    }

    private void recordSeen(UUID questionVersionId) {
        UUID battleId = UUID.randomUUID();
        rounds.allow(battleId, questionVersionId);
        useCase.record(
                new RecordExposureCommand(accountId, questionVersionId, battleId), actor(accountId));
    }

    private List<UUID> seedPool(int n) {
        List<UUID> ids = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            ids.add(seedQuestion());
        }
        return ids;
    }

    private UUID seedQuestion() {
        QuestionVersion q = QuestionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "ACTIVE",
                "MEDIUM",
                "STANDARD",
                "Score clarity.",
                "src",
                "lic",
                HASH,
                author,
                approver,
                NOW.minusSeconds(30));
        questions.create(q);
        return q.id();
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    static final class FakeRounds implements RoundExistencePort {
        final Set<String> allowed = ConcurrentHashMap.newKeySet();

        void allow(UUID battleId, UUID questionVersionId) {
            allowed.add(battleId + ":" + questionVersionId);
        }

        @Override
        public boolean isRoundCreatedForQuestion(UUID battleId, UUID questionVersionId) {
            return allowed.contains(battleId + ":" + questionVersionId);
        }
    }

    static final class InMemoryExposures implements QuestionExposureRepository {
        final List<QuestionExposure> rows = new ArrayList<>();

        @Override
        public QuestionExposure record(QuestionExposure exposure) {
            rows.add(exposure);
            return exposure;
        }

        @Override
        public Optional<QuestionExposure> find(
                UUID accountId, UUID questionVersionId, UUID battleId) {
            return rows.stream()
                    .filter(r -> r.accountId().equals(accountId)
                            && r.questionVersionId().equals(questionVersionId)
                            && r.battleId().equals(battleId))
                    .findFirst();
        }

        @Override
        public List<QuestionExposure> findRecentByAccount(UUID accountId, int limit) {
            return rows.stream()
                    .filter(r -> r.accountId().equals(accountId))
                    .sorted(Comparator.comparing(QuestionExposure::exposedAt).reversed())
                    .limit(limit)
                    .toList();
        }
    }

    static final class InMemoryQuestions implements QuestionVersionRepository {
        final Map<UUID, QuestionVersion> byId = new ConcurrentHashMap<>();

        @Override
        public QuestionVersion create(QuestionVersion version) {
            byId.put(version.id(), version);
            return version;
        }

        @Override
        public Optional<QuestionVersion> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<QuestionVersion> findIdentity(UUID questionId, int version, String language) {
            return Optional.empty();
        }

        @Override
        public List<QuestionVersion> findActiveByLanguage(String language) {
            return byId.values().stream()
                    .filter(v -> v.stage() == ContentLifecycle.ACTIVE && language.equals(v.language()))
                    .toList();
        }

        @Override
        public boolean activate(UUID id, String expectedLifecycle, UUID approverId, Instant activatedAt) {
            return false;
        }

        @Override
        public boolean suspend(UUID id, String expectedLifecycle) {
            return false;
        }
    }
}
