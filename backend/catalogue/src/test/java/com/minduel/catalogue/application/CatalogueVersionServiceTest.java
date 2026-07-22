package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.CatalogueVersionService.PublishCommand;
import com.minduel.catalogue.application.CatalogueVersionService.PublishedCatalogueVersion;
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

final class CatalogueVersionServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-31T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);

    private InMemoryCompetitions competitions;
    private InMemoryQuestions questions;
    private RecordingCache cache;
    private CatalogueVersionService service;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        competitions = new InMemoryCompetitions();
        questions = new InMemoryQuestions();
        cache = new RecordingCache();
        service = new CatalogueVersionService(competitions, questions, cache, CLOCK);
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void publishesImmutableHashAndInvalidatesAndroidAndAdminCaches() {
        competitions.create(activeCompetition("en", HASH_A));
        questions.create(activeQuestion("en", HASH_B));

        PublishedCatalogueVersion published = service.publish(new PublishCommand("catalogue-2026.07.31"));

        assertEquals("catalogue-2026.07.31", published.catalogueVersion());
        assertEquals(64, published.contentHash().length());
        assertEquals(NOW, published.publishedAt());
        assertEquals(1, published.activeCompetitionCount());
        assertEquals(1, published.activeQuestionCount());
        assertEquals(published, service.current().orElseThrow());
        assertEquals(1, cache.android.size());
        assertEquals(1, cache.admin.size());
        assertEquals(published.catalogueVersion(), cache.android.getFirst().version());
        assertEquals(published.contentHash(), cache.android.getFirst().hash());
        assertEquals(published.contentHash(), cache.admin.getFirst().hash());
    }

    @Test
    void hashIsStableForSameActiveSetAndChangesWhenContentChanges() {
        competitions.create(activeCompetition("en", HASH_A));
        questions.create(activeQuestion("en", HASH_B));
        String first = service.publish(new PublishCommand("v1")).contentHash();
        String second = service.publish(new PublishCommand("v1")).contentHash();
        assertEquals(first, second);

        competitions.create(activeCompetition("ar", HASH_A));
        String third = service.publish(new PublishCommand("v1")).contentHash();
        assertNotEquals(first, third);
    }

    @Test
    void suspendedContentIsExcludedFromPublishedHash() {
        CompetitionVersion competition = activeCompetition("en", HASH_A);
        competitions.create(competition);
        String withActive = service.publish(new PublishCommand("snap")).contentHash();

        competitions.suspend(competition.id(), "ACTIVE");
        String afterSuspend = service.publish(new PublishCommand("snap")).contentHash();
        assertNotEquals(withActive, afterSuspend);
        assertEquals(0, service.current().orElseThrow().activeCompetitionCount());
    }

    @Test
    void invalidateCachesForCurrentReplaysPublication() {
        competitions.create(activeCompetition("en", HASH_A));
        PublishedCatalogueVersion published = service.publish(new PublishCommand("v-cache"));
        cache.android.clear();
        cache.admin.clear();

        service.invalidateCachesForCurrent();
        assertEquals(1, cache.android.size());
        assertEquals(published.contentHash(), cache.android.getFirst().hash());
        assertEquals(1, cache.admin.size());
    }

    private CompetitionVersion activeCompetition(String language, String hash) {
        return CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                "ACTIVE",
                "MEDIUM",
                15,
                "STANDARD",
                hash,
                author,
                approver,
                NOW.minusSeconds(10));
    }

    private QuestionVersion activeQuestion(String language, String hash) {
        return QuestionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                "ACTIVE",
                "MEDIUM",
                "STANDARD",
                "guidance",
                "src",
                "lic",
                hash,
                author,
                approver,
                NOW.minusSeconds(10));
    }

    static final class RecordingCache implements CatalogueCacheInvalidationPort {
        record Call(String version, String hash) {}

        final List<Call> android = new ArrayList<>();
        final List<Call> admin = new ArrayList<>();

        @Override
        public void invalidateAndroidCatalogueCaches(String catalogueVersion, String contentHash) {
            android.add(new Call(catalogueVersion, contentHash));
        }

        @Override
        public void invalidateAdminCatalogueCaches(String catalogueVersion, String contentHash) {
            admin.add(new Call(catalogueVersion, contentHash));
        }
    }

    static final class InMemoryCompetitions implements CompetitionVersionRepository {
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
