package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class SearchCompetitionsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-31T12:00:00Z");
    private static final String HASH = "a".repeat(64);

    private InMemoryVersions versions;
    private InMemoryLocalisations localisations;
    private SearchCompetitionsUseCase useCase;
    private UUID accountId;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        localisations = new InMemoryLocalisations();
        useCase = new SearchCompetitionsUseCase(versions, localisations);
        accountId = UUID.randomUUID();
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void rejectsUnauthenticatedActor() {
        ActorContext actor = new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.search(query(), actor));
    }

    @Test
    void rejectsLimitAboveOneHundred() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en, null, 101, null, List.of(), null, List.of()));
    }

    @Test
    void returnsOnlyActiveExactLanguageWithinContentBoundaries() {
        CompetitionVersion enActive = seedActive("en", "STANDARD", "Philosophy duel", List.of());
        seedActive("ar", "STANDARD", "نقاش", List.of());
        CompetitionVersion suspended = seed("en", "SUSPENDED", "Ghost", List.of(), author, approver, NOW);
        versions.byId.put(suspended.id(), suspended);
        CompetitionVersion restricted = seedActive("en", "RESTRICTED", "Unsafe", List.of("adult"));
        seedActive("en", "STANDARD", "Excluded warning topic", List.of("time-pressure"));

        ListCompetitionsResult result = useCase.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        null,
                        20,
                        null,
                        List.of(),
                        null,
                        List.of("time-pressure")),
                authenticated());

        assertEquals(1, result.items().size());
        assertEquals(enActive.id(), result.items().getFirst().competitionVersionId());
        assertEquals("Philosophy duel", result.items().getFirst().title());
        assertNotNull(result.activityBucket());
        assertNull(result.nextCursor());
        assertTrue(result.items().stream().noneMatch(i -> i.competitionVersionId().equals(restricted.id())));
    }

    @Test
    void appliesSearchFilterAndCursorPagination() {
        CompetitionVersion first = seedActive("en", "STANDARD", "Alpha debate", List.of());
        CompetitionVersion second = seedActive("en", "STANDARD", "Beta debate", List.of());
        seedActive("en", "STANDARD", "Unrelated cooking", List.of());

        ListCompetitionsResult page1 = useCase.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en, null, 1, "debate", List.of(), null, List.of()),
                authenticated());
        assertEquals(1, page1.items().size());
        assertTrue(page1.items().getFirst().title().toLowerCase().contains("debate"));
        assertNotNull(page1.nextCursor());

        ListCompetitionsResult page2 = useCase.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        page1.nextCursor(),
                        1,
                        "debate",
                        List.of(),
                        null,
                        List.of()),
                authenticated());
        assertEquals(1, page2.items().size());
        assertTrue(
                page1.items().getFirst().competitionVersionId().equals(first.id())
                        || page1.items().getFirst().competitionVersionId().equals(second.id()));
        assertTrue(
                page2.items().getFirst().competitionVersionId().equals(first.id())
                        || page2.items().getFirst().competitionVersionId().equals(second.id()));
        assertTrue(!page1.items()
                .getFirst()
                .competitionVersionId()
                .equals(page2.items().getFirst().competitionVersionId()));
    }

    @Test
    void appliesDifficultyFilterAndSafeActivityBucket() {
        seedActive("en", "STANDARD", "Easy match", List.of(), "EASY");
        seedActive("en", "STANDARD", "Hard match", List.of(), "HARD");
        ListCompetitionsResult beginners = useCase.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        null,
                        20,
                        null,
                        List.of(),
                        ListCompetitionsQuery.Difficulty.BEGINNER,
                        List.of()),
                authenticated());
        assertEquals(1, beginners.items().size());
        assertEquals(ListCompetitionsResult.Difficulty.BEGINNER, beginners.items().getFirst().difficulty());
        assertEquals(ListCompetitionsResult.ActivityBucket.MODERATE, beginners.activityBucket());
    }

    @Test
    void rejectsInvalidCursor() {
        assertThrows(
                IllegalArgumentException.class,
                () -> useCase.search(
                        new ListCompetitionsQuery(
                                ListCompetitionsQuery.Language.en,
                                "%%%not-base64%%%",
                                10,
                                null,
                                List.of(),
                                null,
                                List.of()),
                        authenticated()));
    }

    private ActorContext authenticated() {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static ListCompetitionsQuery query() {
        return new ListCompetitionsQuery(
                ListCompetitionsQuery.Language.en, null, 20, null, List.of(), null, List.of());
    }

    private CompetitionVersion seedActive(
            String language, String safety, String title, List<String> warnings) {
        return seedActive(language, safety, title, warnings, "MEDIUM");
    }

    private CompetitionVersion seedActive(
            String language, String safety, String title, List<String> warnings, String difficulty) {
        Instant activatedAt = NOW.plusSeconds(versions.byId.size());
        CompetitionVersion version = seed(
                language, "ACTIVE", title, warnings, author, approver, activatedAt, difficulty, safety);
        versions.create(version);
        localisations.create(new CompetitionLocalisation(
                version.id(), title, title + " description for catalogue search.", List.of(), warnings));
        return version;
    }

    private CompetitionVersion seed(
            String language,
            String lifecycle,
            String title,
            List<String> warnings,
            UUID authorId,
            UUID approverId,
            Instant activatedAt) {
        return seed(language, lifecycle, title, warnings, authorId, approverId, activatedAt, "MEDIUM", "STANDARD");
    }

    private CompetitionVersion seed(
            String language,
            String lifecycle,
            String title,
            List<String> warnings,
            UUID authorId,
            UUID approverId,
            Instant activatedAt,
            String difficulty,
            String safety) {
        return CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                lifecycle,
                difficulty,
                15,
                safety,
                HASH,
                authorId,
                approverId,
                activatedAt);
    }

    static final class InMemoryVersions implements CompetitionVersionRepository {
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
                    .filter(v -> "ACTIVE".equals(v.lifecycle()) && language.equals(v.language()))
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
            return new ArrayList<>(byVersion.values());
        }
    }
}
