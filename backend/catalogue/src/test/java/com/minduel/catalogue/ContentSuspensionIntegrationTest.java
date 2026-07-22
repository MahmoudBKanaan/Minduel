package com.minduel.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.ActorContext;
import com.minduel.catalogue.application.GetCompetitionQuery;
import com.minduel.catalogue.application.GetCompetitionResult;
import com.minduel.catalogue.application.GetCompetitionUseCase;
import com.minduel.catalogue.application.ListCompetitionsQuery;
import com.minduel.catalogue.application.ListCompetitionsResult;
import com.minduel.catalogue.application.ObjectForbiddenException;
import com.minduel.catalogue.application.SearchCompetitionsUseCase;
import com.minduel.catalogue.application.SuspendContentUseCase;
import com.minduel.catalogue.application.SuspendContentUseCase.ContentKind;
import com.minduel.catalogue.application.SuspendContentUseCase.SuspendContentCommand;
import com.minduel.catalogue.application.port.CatalogueCacheInvalidationPort;
import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionQuestion;
import com.minduel.catalogue.domain.CompetitionQuestionRepository;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.math.BigDecimal;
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

/**
 * Content suspension integration (KB §13.1 / FR-045): new catalogue selections stop immediately;
 * historical battle references still resolve by version id.
 */
final class ContentSuspensionIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-08-01T13:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "b".repeat(64);

    private InMemoryCompetitionVersions competitions;
    private InMemoryQuestionVersions questions;
    private InMemoryLocalisations localisations;
    private InMemoryMembership membership;
    private RecordingCache cache;
    private SuspendContentUseCase suspend;
    private SearchCompetitionsUseCase search;
    private GetCompetitionUseCase getCompetition;
    private UUID operator;
    private UUID participant;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        competitions = new InMemoryCompetitionVersions();
        questions = new InMemoryQuestionVersions();
        localisations = new InMemoryLocalisations();
        membership = new InMemoryMembership();
        cache = new RecordingCache();
        suspend = new SuspendContentUseCase(competitions, questions, cache, CLOCK);
        search = new SearchCompetitionsUseCase(competitions, localisations);
        getCompetition = new GetCompetitionUseCase(competitions, localisations, membership, questions);
        operator = UUID.randomUUID();
        participant = UUID.randomUUID();
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void suspensionStopsNewCatalogueSelections() {
        CompetitionVersion active = seedActiveCompetition("Live duel");
        seedQuestions(active, 12);

        ListCompetitionsResult before = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en, null, 20, null, List.of(), null, List.of()),
                actor(participant));
        assertEquals(1, before.items().size());
        assertEquals(active.id(), before.items().getFirst().competitionVersionId());

        GetCompetitionResult detailBefore = getCompetition.get(
                new GetCompetitionQuery(active.id(), GetCompetitionQuery.Language.en), actor(participant));
        assertTrue(detailBefore.joinable());

        suspend.suspend(
                new SuspendContentCommand(ContentKind.COMPETITION_VERSION, active.id(), "safety hold"),
                actor(operator));

        assertEquals(
                ContentLifecycle.SUSPENDED,
                competitions.findById(active.id()).orElseThrow().stage());

        ListCompetitionsResult after = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en, null, 20, null, List.of(), null, List.of()),
                actor(participant));
        assertTrue(after.items().isEmpty(), "suspended content must not appear in new selections");

        assertThrows(
                ObjectForbiddenException.class,
                () -> getCompetition.get(
                        new GetCompetitionQuery(active.id(), GetCompetitionQuery.Language.en),
                        actor(participant)));
    }

    @Test
    void historicalBattleReferencesStillResolveAfterSuspension() {
        CompetitionVersion active = seedActiveCompetition("Historical duel");
        seedQuestions(active, 10);
        UUID battleReferenceVersionId = active.id();
        String historicalHash = active.contentHash();
        UUID competitionId = active.competitionId();

        // Battle layer would store competitionVersionId; suspension must not delete the row.
        suspend.suspend(
                new SuspendContentCommand(
                        ContentKind.COMPETITION_VERSION, battleReferenceVersionId, "legal review"),
                actor(operator));

        CompetitionVersion historical =
                competitions.findById(battleReferenceVersionId).orElseThrow();
        assertEquals(battleReferenceVersionId, historical.id());
        assertEquals(competitionId, historical.competitionId());
        assertEquals(historicalHash, historical.contentHash());
        assertEquals(ContentLifecycle.SUSPENDED, historical.stage());
        // Localisation retained for historical display in battle history.
        assertTrue(localisations.findByVersion(battleReferenceVersionId).isPresent());
        assertEquals(
                "Historical duel",
                localisations.findByVersion(battleReferenceVersionId).orElseThrow().title());
    }

    @Test
    void suspendedQuestionStopsNewSelectionButRemainsLoadableById() {
        CompetitionVersion competition = seedActiveCompetition("Pool");
        QuestionVersion question = seedActiveQuestion("en");
        membership.create(new CompetitionQuestion(competition.id(), question.id(), BigDecimal.ONE));
        for (int i = 0; i < 11; i++) {
            seedQuestions(competition, 1);
        }

        suspend.suspend(
                new SuspendContentCommand(ContentKind.QUESTION_VERSION, question.id(), "quality"),
                actor(operator));

        QuestionVersion stored = questions.findById(question.id()).orElseThrow();
        assertEquals(ContentLifecycle.SUSPENDED, stored.stage());
        assertEquals(question.id(), stored.id());
        assertEquals(question.contentHash(), stored.contentHash());

        // Suspended question remains loadable by id for historical rounds.
        assertEquals(question.id(), questions.findById(question.id()).orElseThrow().id());
        // New selection pools exclude non-ACTIVE questions.
        long activeLinked = membership.findByCompetitionVersion(competition.id()).stream()
                .map(CompetitionQuestion::questionVersionId)
                .map(id -> questions.findById(id).orElseThrow())
                .filter(q -> q.stage() == ContentLifecycle.ACTIVE)
                .count();
        assertTrue(activeLinked >= 11);
        assertFalse(
                membership.findByCompetitionVersion(competition.id()).stream()
                        .map(CompetitionQuestion::questionVersionId)
                        .map(id -> questions.findById(id).orElseThrow())
                        .filter(q -> q.stage() == ContentLifecycle.ACTIVE)
                        .map(QuestionVersion::id)
                        .anyMatch(id -> id.equals(question.id())));
    }

    private CompetitionVersion seedActiveCompetition(String title) {
        CompetitionVersion version = CompetitionVersion.identity(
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
                NOW.minusSeconds(30));
        competitions.create(version);
        localisations.create(new CompetitionLocalisation(
                version.id(), title, title + " description", List.of("example"), List.of()));
        return version;
    }

    private void seedQuestions(CompetitionVersion competition, int count) {
        for (int i = 0; i < count; i++) {
            QuestionVersion q = seedActiveQuestion("en");
            membership.create(new CompetitionQuestion(competition.id(), q.id(), BigDecimal.ONE));
        }
    }

    private QuestionVersion seedActiveQuestion(String language) {
        QuestionVersion q = QuestionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                "ACTIVE",
                "MEDIUM",
                "STANDARD",
                "Score clarity.",
                "src",
                "lic",
                HASH,
                author,
                approver,
                NOW.minusSeconds(10));
        questions.create(q);
        return q;
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    static final class RecordingCache implements CatalogueCacheInvalidationPort {
        @Override
        public void invalidateAndroidCatalogueCaches(String catalogueVersion, String contentHash) {}

        @Override
        public void invalidateAdminCatalogueCaches(String catalogueVersion, String contentHash) {}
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

    static final class InMemoryLocalisations implements CompetitionLocalisationRepository {
        final Map<UUID, CompetitionLocalisation> byVersion = new ConcurrentHashMap<>();

        @Override
        public CompetitionLocalisation create(CompetitionLocalisation localisation) {
            byVersion.put(localisation.competitionVersionId(), localisation);
            return localisation;
        }

        @Override
        public Optional<CompetitionLocalisation> findByVersion(UUID competitionVersionId) {
            return Optional.ofNullable(byVersion.get(competitionVersionId));
        }

        @Override
        public List<CompetitionLocalisation> search(String query, int limit) {
            return List.copyOf(byVersion.values());
        }
    }

    static final class InMemoryMembership implements CompetitionQuestionRepository {
        final List<CompetitionQuestion> rows = new ArrayList<>();

        @Override
        public CompetitionQuestion create(CompetitionQuestion association) {
            rows.add(association);
            return association;
        }

        @Override
        public Optional<CompetitionQuestion> find(UUID competitionVersionId, UUID questionVersionId) {
            return Optional.empty();
        }

        @Override
        public List<CompetitionQuestion> findByCompetitionVersion(UUID competitionVersionId) {
            return rows.stream()
                    .filter(r -> r.competitionVersionId().equals(competitionVersionId))
                    .toList();
        }

        @Override
        public List<CompetitionQuestion> findByQuestionVersion(UUID questionVersionId) {
            return List.of();
        }
    }
}
