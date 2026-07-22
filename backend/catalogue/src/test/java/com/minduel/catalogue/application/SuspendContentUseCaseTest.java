package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.SuspendContentUseCase.ContentKind;
import com.minduel.catalogue.application.SuspendContentUseCase.SuspendContentCommand;
import com.minduel.catalogue.application.SuspendContentUseCase.SuspendContentResult;
import com.minduel.catalogue.application.port.CatalogueCacheInvalidationPort;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class SuspendContentUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-31T16:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "f".repeat(64);

    private InMemoryCompetitionVersions competitions;
    private InMemoryQuestionVersions questions;
    private RecordingCache cache;
    private SuspendContentUseCase useCase;
    private UUID operator;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        competitions = new InMemoryCompetitionVersions();
        questions = new InMemoryQuestionVersions();
        cache = new RecordingCache();
        useCase = new SuspendContentUseCase(competitions, questions, cache, CLOCK);
        operator = UUID.randomUUID();
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void suspendsActiveCompetitionAndPreservesHistoricalRow() {
        CompetitionVersion active = activeCompetition();
        competitions.create(active);

        SuspendContentResult result = useCase.suspend(
                new SuspendContentCommand(
                        ContentKind.COMPETITION_VERSION, active.id(), "safety investigation"),
                actor(operator));

        assertEquals(ContentLifecycle.SUSPENDED, result.lifecycle());
        assertEquals(NOW, result.suspendedAt());
        assertEquals(HASH, result.contentHash());
        CompetitionVersion stored = competitions.findById(active.id()).orElseThrow();
        assertEquals(ContentLifecycle.SUSPENDED, stored.stage());
        // Same id retained for historical battle references.
        assertEquals(active.id(), stored.id());
        assertEquals(active.contentHash(), stored.contentHash());
        assertEquals(1, cache.android.size());
        assertEquals(1, cache.admin.size());
        assertTrue(cache.android.getFirst().contains(active.id().toString())
                || cache.android.getFirst().startsWith("competition:"));
    }

    @Test
    void suspendsActiveQuestionAndInvalidatesCaches() {
        QuestionVersion active = activeQuestion();
        questions.create(active);

        SuspendContentResult result = useCase.suspend(
                new SuspendContentCommand(ContentKind.QUESTION_VERSION, active.id(), "quality flag"),
                actor(operator));

        assertEquals(ContentLifecycle.SUSPENDED, result.lifecycle());
        assertEquals(active.id(), questions.findById(active.id()).orElseThrow().id());
        assertEquals(ContentLifecycle.SUSPENDED, questions.findById(active.id()).orElseThrow().stage());
        assertEquals(1, cache.android.size());
        assertEquals(1, cache.admin.size());
    }

    @Test
    void isIdempotentWhenAlreadySuspendedAndRejectsDraft() {
        CompetitionVersion active = activeCompetition();
        competitions.create(active);
        useCase.suspend(
                new SuspendContentCommand(ContentKind.COMPETITION_VERSION, active.id(), "first"),
                actor(operator));
        cache.android.clear();
        cache.admin.clear();

        SuspendContentResult again = useCase.suspend(
                new SuspendContentCommand(ContentKind.COMPETITION_VERSION, active.id(), "second"),
                actor(operator));
        assertEquals(ContentLifecycle.SUSPENDED, again.lifecycle());
        assertTrue(cache.android.isEmpty());

        CompetitionVersion draft = CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "DRAFT",
                "MEDIUM",
                15,
                "STANDARD",
                HASH,
                author,
                null,
                null);
        competitions.create(draft);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.suspend(
                        new SuspendContentCommand(ContentKind.COMPETITION_VERSION, draft.id(), "nope"),
                        actor(operator)));
    }

    @Test
    void requiresAuthenticatedActor() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.suspend(
                        new SuspendContentCommand(
                                ContentKind.COMPETITION_VERSION, UUID.randomUUID(), "reason"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1")));
    }

    private CompetitionVersion activeCompetition() {
        return CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "ACTIVE",
                "MEDIUM",
                15,
                "STANDARD",
                HASH,
                author,
                approver,
                NOW.minusSeconds(60));
    }

    private QuestionVersion activeQuestion() {
        return QuestionVersion.identity(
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
                NOW.minusSeconds(60));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    static final class RecordingCache implements CatalogueCacheInvalidationPort {
        final List<String> android = new ArrayList<>();
        final List<String> admin = new ArrayList<>();

        @Override
        public void invalidateAndroidCatalogueCaches(String catalogueVersion, String contentHash) {
            android.add(catalogueVersion + "|" + contentHash);
        }

        @Override
        public void invalidateAdminCatalogueCaches(String catalogueVersion, String contentHash) {
            admin.add(catalogueVersion + "|" + contentHash);
        }
    }

    static final class InMemoryCompetitionVersions implements CompetitionVersionRepository {
        final Map<UUID, CompetitionVersion> byId = new ConcurrentHashMap<>();

        @Override
        public CompetitionVersion create(CompetitionVersion version) {
            byId.put(version.id(), version);
            return version;
        }

        @Override
        public Optional<CompetitionVersion> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<CompetitionVersion> findIdentity(UUID competitionId, int version, String language) {
            return Optional.empty();
        }

        @Override
        public List<CompetitionVersion> findActiveByLanguage(String language) {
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
            CompetitionVersion current = byId.get(id);
            if (current == null || !expectedLifecycle.equals(current.lifecycle())) {
                return false;
            }
            CompetitionVersion suspended = CompetitionVersion.identity(
                    current.id(),
                    current.competitionId(),
                    current.version(),
                    current.language(),
                    "SUSPENDED",
                    current.difficulty(),
                    current.durationMinutes(),
                    current.safetyClass(),
                    current.contentHash(),
                    current.authorId(),
                    current.approverId(),
                    current.activatedAt());
            byId.put(id, suspended);
            return true;
        }
    }

    static final class InMemoryQuestionVersions implements QuestionVersionRepository {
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
            return List.of();
        }

        @Override
        public boolean activate(UUID id, String expectedLifecycle, UUID approverId, Instant activatedAt) {
            return false;
        }

        @Override
        public boolean suspend(UUID id, String expectedLifecycle) {
            QuestionVersion current = byId.get(id);
            if (current == null || !expectedLifecycle.equals(current.lifecycle())) {
                return false;
            }
            QuestionVersion suspended = QuestionVersion.identity(
                    current.id(),
                    current.questionId(),
                    current.version(),
                    current.language(),
                    "SUSPENDED",
                    current.difficulty(),
                    current.safetyClass(),
                    current.scoringGuidance(),
                    current.sourceRef(),
                    current.licenceRef(),
                    current.contentHash(),
                    current.authorId(),
                    current.approverId(),
                    current.activatedAt());
            byId.put(id, suspended);
            return true;
        }
    }
}
