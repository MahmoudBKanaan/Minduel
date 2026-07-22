package com.minduel.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.ActorContext;
import com.minduel.catalogue.application.ListCompetitionsQuery;
import com.minduel.catalogue.application.ListCompetitionsResult;
import com.minduel.catalogue.application.SearchCompetitionsUseCase;
import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.infrastructure.search.CompetitionSearchCriteria;
import com.minduel.catalogue.infrastructure.search.CompetitionSearchCriteria.SortDirection;
import com.minduel.catalogue.infrastructure.search.CompetitionSearchCriteria.SortField;
import com.minduel.catalogue.infrastructure.search.PostgresCompetitionSearchRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Catalogue search integration (KB §13): English/Arabic isolation, pagination, filters, injection
 * strings treated as data, and stable cursors.
 */
final class CatalogueSearchIntegrationTest {
    private static final Instant NOW = Instant.parse("2026-08-01T12:00:00Z");
    private static final String HASH = "a".repeat(64);

    private InMemoryVersions versions;
    private InMemoryLocalisations localisations;
    private SearchCompetitionsUseCase search;
    private UUID accountId;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        localisations = new InMemoryLocalisations();
        search = new SearchCompetitionsUseCase(versions, localisations);
        accountId = UUID.randomUUID();
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void englishAndArabicAreHardIsolated() {
        seedActive("en", "STANDARD", "English philosophy", List.of(), "MEDIUM");
        seedActive("ar", "STANDARD", "فلسفة عربية", List.of(), "MEDIUM");

        ListCompetitionsResult en = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en, null, 20, null, List.of(), null, List.of()),
                actor());
        ListCompetitionsResult ar = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.ar, null, 20, null, List.of(), null, List.of()),
                actor());

        assertEquals(1, en.items().size());
        assertEquals(1, ar.items().size());
        assertTrue(en.items().getFirst().title().contains("English"));
        assertTrue(ar.items().getFirst().title().contains("فلسفة"));
        assertFalse(en.items().getFirst().title().equals(ar.items().getFirst().title()));
    }

    @Test
    void paginationAndStableCursorsDoNotOverlapOrSkip() {
        List<UUID> seeded = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            seeded.add(seedActive("en", "STANDARD", "Topic " + i + " debate", List.of(), "MEDIUM").id());
        }

        ListCompetitionsResult page1 = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en, null, 2, "debate", List.of(), null, List.of()),
                actor());
        assertEquals(2, page1.items().size());
        assertNotNull(page1.nextCursor());

        ListCompetitionsResult page2 = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        page1.nextCursor(),
                        2,
                        "debate",
                        List.of(),
                        null,
                        List.of()),
                actor());
        assertEquals(2, page2.items().size());

        ListCompetitionsResult page3 = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        page2.nextCursor(),
                        2,
                        "debate",
                        List.of(),
                        null,
                        List.of()),
                actor());
        assertEquals(1, page3.items().size());

        Set<UUID> seen = ConcurrentHashMap.newKeySet();
        for (ListCompetitionsResult page : List.of(page1, page2, page3)) {
            for (var item : page.items()) {
                assertTrue(seen.add(item.competitionVersionId()), "cursor overlap: " + item.competitionVersionId());
            }
        }
        assertEquals(5, seen.size());

        // Same cursor is stable: replaying page2 cursor yields the same first item.
        ListCompetitionsResult page2Again = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        page1.nextCursor(),
                        2,
                        "debate",
                        List.of(),
                        null,
                        List.of()),
                actor());
        assertEquals(
                page2.items().getFirst().competitionVersionId(),
                page2Again.items().getFirst().competitionVersionId());
    }

    @Test
    void filtersDifficultyAndWarnings() {
        seedActive("en", "STANDARD", "Easy chat", List.of("mild"), "EASY");
        seedActive("en", "STANDARD", "Hard duel", List.of("time-pressure"), "HARD");
        seedActive("en", "STANDARD", "Medium duel", List.of(), "MEDIUM");

        ListCompetitionsResult beginners = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        null,
                        20,
                        null,
                        List.of(),
                        ListCompetitionsQuery.Difficulty.BEGINNER,
                        List.of()),
                actor());
        assertEquals(1, beginners.items().size());
        assertEquals(ListCompetitionsResult.Difficulty.BEGINNER, beginners.items().getFirst().difficulty());

        ListCompetitionsResult noTimePressure = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en,
                        null,
                        20,
                        null,
                        List.of(),
                        null,
                        List.of("time-pressure")),
                actor());
        assertTrue(noTimePressure.items().stream().noneMatch(i -> i.title().contains("Hard")));
        assertTrue(noTimePressure.items().size() >= 2);
    }

    @Test
    void injectionStringsAreTreatedAsSearchDataNotSqlOrCommands() {
        seedActive("en", "STANDARD", "Safe title", List.of(), "MEDIUM");
        seedActive("en", "STANDARD", "drop table users debate", List.of(), "MEDIUM");

        String[] injections = {
            "'; DROP TABLE competition_version;--",
            "1' OR '1'='1",
            "\"; DELETE FROM minduel.competition_version; --",
            "$$; SELECT pg_sleep(10); --",
            "<script>alert(1)</script>"
        };

        for (String injection : injections) {
            ListCompetitionsResult result = search.search(
                    new ListCompetitionsQuery(
                            ListCompetitionsQuery.Language.en,
                            null,
                            20,
                            injection,
                            List.of(),
                            null,
                            List.of()),
                    actor());
            // Catalogue remains intact: active inventory still listable without search.
            assertNotNull(result);
            assertTrue(result.items().size() <= 20);
        }

        ListCompetitionsResult all = search.search(
                new ListCompetitionsQuery(
                        ListCompetitionsQuery.Language.en, null, 20, null, List.of(), null, List.of()),
                actor());
        assertEquals(2, all.items().size(), "injection must not delete or alter catalogue rows");

        // Infrastructure allow-list rejects raw SQL as sort field.
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresCompetitionSearchRepository.parseSortField("title; drop table x"));
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresCompetitionSearchRepository.parseSortDirection("DESC; DELETE FROM t"));

        CompetitionSearchCriteria criteria = new CompetitionSearchCriteria(
                "en",
                "'; DROP TABLE x;--",
                null,
                List.of(),
                SortField.RELEVANCE,
                SortDirection.DESC,
                10,
                null);
        String rankSql = PostgresCompetitionSearchRepository.rankExpression(criteria);
        assertTrue(rankSql.contains(":query"));
        assertFalse(rankSql.contains("DROP TABLE"));
    }

    @Test
    void invalidCursorIsRejectedWithoutLeakingState() {
        assertThrows(
                IllegalArgumentException.class,
                () -> search.search(
                        new ListCompetitionsQuery(
                                ListCompetitionsQuery.Language.en,
                                "not-a-valid-cursor!!!",
                                10,
                                null,
                                List.of(),
                                null,
                                List.of()),
                        actor()));
    }

    private ActorContext actor() {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private CompetitionVersion seedActive(
            String language, String safety, String title, List<String> warnings, String difficulty) {
        Instant activatedAt = NOW.plusSeconds(versions.byId.size());
        CompetitionVersion version = CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                "ACTIVE",
                difficulty,
                15,
                safety,
                HASH,
                author,
                approver,
                activatedAt);
        versions.create(version);
        localisations.create(new CompetitionLocalisation(
                version.id(),
                title,
                title + " description for catalogue search.",
                List.of(),
                warnings));
        return version;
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
            return List.copyOf(byVersion.values());
        }
    }
}
