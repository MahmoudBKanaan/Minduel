package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.ActivateCompetitionUseCase.ActivateCompetitionCommand;
import com.minduel.catalogue.application.ActivateCompetitionUseCase.ActivateCompetitionResult;
import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionQuestion;
import com.minduel.catalogue.domain.CompetitionQuestionRepository;
import com.minduel.catalogue.domain.CompetitionVector;
import com.minduel.catalogue.domain.CompetitionVectorRepository;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class ActivateCompetitionUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-31T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "e".repeat(64);

    private InMemoryVersions versions;
    private InMemoryLocalisations localisations;
    private InMemoryVectors vectors;
    private InMemoryMembership membership;
    private InMemoryQuestions questions;
    private ActivateCompetitionUseCase useCase;
    private UUID author;
    private UUID approver;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        localisations = new InMemoryLocalisations();
        vectors = new InMemoryVectors();
        membership = new InMemoryMembership();
        questions = new InMemoryQuestions();
        useCase = new ActivateCompetitionUseCase(
                versions, localisations, vectors, membership, questions, CLOCK);
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
    }

    @Test
    void activatesWhenTwoPersonApprovalLocalisationVectorAndTenQuestionsPresent() {
        CompetitionVersion approved = approvedVersion();
        versions.create(approved);
        localisations.create(new CompetitionLocalisation(
                approved.id(),
                "Ready competition",
                "Fully reviewed bilingual-safe description.",
                List.of("Example"),
                List.of()));
        vectors.create(new CompetitionVector(approved.id(), zeroVector(), "affinity-v1"));
        for (int i = 0; i < 10; i++) {
            linkActiveQuestion(approved);
        }

        ActivateCompetitionResult result = useCase.activate(
                new ActivateCompetitionCommand(approved.id(), approver, "licence-record-001"),
                actor(approver));

        assertEquals(ContentLifecycle.ACTIVE, result.lifecycle());
        assertEquals(NOW, result.activatedAt());
        assertEquals(10, result.eligibleQuestionCount());
        assertEquals("ACTIVE", versions.byId.get(approved.id()).lifecycle());
        assertEquals(approver, versions.byId.get(approved.id()).approverId());
    }

    @Test
    void rejectsAuthorSelfApproval() {
        CompetitionVersion approved = approvedVersion();
        versions.create(approved);
        seedGates(approved, 10);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), author, "licence-record-001"),
                        actor(author)));
    }

    @Test
    void rejectsMissingLocalisationReviewVectorOrInsufficientQuestions() {
        CompetitionVersion approved = approvedVersion();
        versions.create(approved);

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-record-001"),
                        actor(approver)));

        localisations.create(new CompetitionLocalisation(
                approved.id(), "TODO placeholder", "description", List.of(), List.of()));
        assertThrows(
                StateConflictException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-record-001"),
                        actor(approver)));

        localisations.byVersion.put(
                approved.id(),
                new CompetitionLocalisation(
                        approved.id(), "Reviewed title", "Reviewed description", List.of(), List.of()));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-record-001"),
                        actor(approver)));

        vectors.create(new CompetitionVector(approved.id(), zeroVector(), "affinity-v1"));
        for (int i = 0; i < 9; i++) {
            linkActiveQuestion(approved);
        }
        assertThrows(
                StateConflictException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-record-001"),
                        actor(approver)));
    }

    @Test
    void rejectsBlankLicenceAndUnauthenticatedOrMismatchedActor() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ActivateCompetitionCommand(UUID.randomUUID(), approver, "  "));
        CompetitionVersion approved = approvedVersion();
        versions.create(approved);
        seedGates(approved, 10);
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-1"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1")));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-1"),
                        actor(UUID.randomUUID())));
    }

    @Test
    void rejectsNonApprovedLifecycle() {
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
        versions.create(draft);
        seedGates(draft, 10);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(draft.id(), approver, "licence-1"), actor(approver)));
    }

    private void seedGates(CompetitionVersion version, int questionCount) {
        localisations.create(new CompetitionLocalisation(
                version.id(), "Reviewed title", "Reviewed description", List.of("ex"), List.of()));
        vectors.create(new CompetitionVector(version.id(), zeroVector(), "affinity-v1"));
        for (int i = 0; i < questionCount; i++) {
            linkActiveQuestion(version);
        }
    }

    private CompetitionVersion approvedVersion() {
        return CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                "en",
                "APPROVED",
                "MEDIUM",
                15,
                "STANDARD",
                HASH,
                author,
                approver,
                null);
    }

    private void linkActiveQuestion(CompetitionVersion competition) {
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
                NOW);
        questions.create(q);
        membership.create(new CompetitionQuestion(competition.id(), q.id(), BigDecimal.ONE));
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static float[] zeroVector() {
        float[] values = new float[32];
        Arrays.fill(values, 0f);
        return values;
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
            return List.of();
        }

        @Override
        public boolean activate(UUID id, String expectedLifecycle, UUID approverId, Instant activatedAt) {
            CompetitionVersion current = byId.get(id);
            if (current == null || !expectedLifecycle.equals(current.lifecycle())) {
                return false;
            }
            if (current.authorId().equals(approverId)) {
                return false;
            }
            CompetitionVersion active = CompetitionVersion.identity(
                    current.id(),
                    current.competitionId(),
                    current.version(),
                    current.language(),
                    "ACTIVE",
                    current.difficulty(),
                    current.durationMinutes(),
                    current.safetyClass(),
                    current.contentHash(),
                    current.authorId(),
                    approverId,
                    activatedAt);
            byId.put(id, active);
            return true;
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

    static final class InMemoryVectors implements CompetitionVectorRepository {
        final Map<UUID, CompetitionVector> byVersion = new ConcurrentHashMap<>();

        @Override
        public CompetitionVector create(CompetitionVector vector) {
            byVersion.put(vector.competitionVersionId(), vector);
            return vector;
        }

        @Override
        public Optional<CompetitionVector> findByVersion(UUID competitionVersionId) {
            return Optional.ofNullable(byVersion.get(competitionVersionId));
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
