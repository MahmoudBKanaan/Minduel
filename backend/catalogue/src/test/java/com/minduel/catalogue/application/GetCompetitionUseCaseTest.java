package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionQuestion;
import com.minduel.catalogue.domain.CompetitionQuestionRepository;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class GetCompetitionUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-31T13:00:00Z");
    private static final String HASH = "b".repeat(64);

    private InMemoryVersions versions;
    private InMemoryLocalisations localisations;
    private InMemoryMembership membership;
    private InMemoryQuestions questions;
    private GetCompetitionUseCase useCase;
    private UUID accountId;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        localisations = new InMemoryLocalisations();
        membership = new InMemoryMembership();
        questions = new InMemoryQuestions();
        useCase = new GetCompetitionUseCase(versions, localisations, membership, questions);
        accountId = UUID.randomUUID();
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void requiresAuthenticatedActor() {
        ActorContext actor = new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1");
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.get(
                        new GetCompetitionQuery(UUID.randomUUID(), GetCompetitionQuery.Language.en), actor));
    }

    @Test
    void returnsAuthorisedActiveVersion() {
        CompetitionVersion version = activeVersion("en");
        versions.create(version);
        localisations.create(new CompetitionLocalisation(
                version.id(),
                "Active duel",
                "A safe active competition description.",
                List.of("Example round"),
                List.of("mild")));
        for (int i = 0; i < 12; i++) {
            linkActiveQuestion(version, "en");
        }

        GetCompetitionResult result = useCase.get(
                new GetCompetitionQuery(version.id(), GetCompetitionQuery.Language.en), authenticated());
        assertEquals(version.id(), result.id());
        assertEquals(version.competitionId(), result.conceptualId());
        assertEquals("Active duel", result.title());
        assertTrue(result.joinable());
        assertEquals(GetCompetitionResult.ActivityBucket.MODERATE, result.activityBucket());
    }

    @Test
    void rejectsSuspendedStaleLanguageMismatchAndRestrictedSafety() {
        CompetitionVersion suspended = seed("en", "SUSPENDED");
        versions.create(suspended);
        localisations.create(loc(suspended.id(), "Suspended"));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.get(
                        new GetCompetitionQuery(suspended.id(), GetCompetitionQuery.Language.en),
                        authenticated()));

        CompetitionVersion retired = seed("en", "RETIRED");
        versions.create(retired);
        localisations.create(loc(retired.id(), "Retired"));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.get(
                        new GetCompetitionQuery(retired.id(), GetCompetitionQuery.Language.en),
                        authenticated()));

        CompetitionVersion activeEn = activeVersion("en");
        versions.create(activeEn);
        localisations.create(loc(activeEn.id(), "English only"));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.get(
                        new GetCompetitionQuery(activeEn.id(), GetCompetitionQuery.Language.ar),
                        authenticated()));

        CompetitionVersion restricted = CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "ACTIVE",
                "MEDIUM",
                15,
                "RESTRICTED",
                HASH,
                author,
                approver,
                NOW);
        versions.create(restricted);
        localisations.create(loc(restricted.id(), "Restricted"));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.get(
                        new GetCompetitionQuery(restricted.id(), GetCompetitionQuery.Language.en),
                        authenticated()));
    }

    @Test
    void joinableFalseWhenFewerThanTenEligibleActiveQuestions() {
        CompetitionVersion version = activeVersion("en");
        versions.create(version);
        localisations.create(loc(version.id(), "Small pool"));
        for (int i = 0; i < 3; i++) {
            linkActiveQuestion(version, "en");
        }
        // Wrong-language and suspended questions do not count.
        linkActiveQuestion(version, "ar");
        QuestionVersion suspendedQ = QuestionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "SUSPENDED",
                "MEDIUM",
                "STANDARD",
                "guidance",
                "src",
                "lic",
                HASH,
                author,
                approver,
                NOW);
        questions.create(suspendedQ);
        membership.create(new CompetitionQuestion(version.id(), suspendedQ.id(), BigDecimal.ONE));

        GetCompetitionResult result = useCase.get(
                new GetCompetitionQuery(version.id(), GetCompetitionQuery.Language.en), authenticated());
        assertFalse(result.joinable());
        assertEquals(GetCompetitionResult.ActivityBucket.QUIET, result.activityBucket());
    }

    private ActorContext authenticated() {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private CompetitionVersion activeVersion(String language) {
        return CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                "ACTIVE",
                "MEDIUM",
                15,
                "STANDARD",
                HASH,
                author,
                approver,
                NOW);
    }

    private CompetitionVersion seed(String language, String lifecycle) {
        return CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                lifecycle,
                "MEDIUM",
                15,
                "STANDARD",
                HASH,
                author,
                "ACTIVE".equals(lifecycle) || "SUSPENDED".equals(lifecycle) || "RETIRED".equals(lifecycle)
                        ? approver
                        : null,
                "DRAFT".equals(lifecycle) || "IN_REVIEW".equals(lifecycle) || "APPROVED".equals(lifecycle)
                        ? null
                        : NOW);
    }

    private static CompetitionLocalisation loc(UUID versionId, String title) {
        return new CompetitionLocalisation(
                versionId, title, title + " description", List.of(), List.of());
    }

    private void linkActiveQuestion(CompetitionVersion competition, String language) {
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
                NOW);
        questions.create(q);
        membership.create(new CompetitionQuestion(competition.id(), q.id(), BigDecimal.ONE));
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
            return List.of();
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
            return List.of();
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
