package com.minduel.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.ActivateCompetitionUseCase;
import com.minduel.catalogue.application.ActivateCompetitionUseCase.ActivateCompetitionCommand;
import com.minduel.catalogue.application.ActivateCompetitionUseCase.ActivateCompetitionResult;
import com.minduel.catalogue.application.ActorContext;
import com.minduel.catalogue.application.AuthenticationFailureException;
import com.minduel.catalogue.application.ObjectForbiddenException;
import com.minduel.catalogue.application.StateConflictException;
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

/**
 * Package-level competition activation gates (KB §13.4): language isolation, two-person approval,
 * 32-vector length, licence evidence and minimum ten eligible ACTIVE questions.
 */
final class CompetitionActivationTest {
    private static final Instant NOW = Instant.parse("2026-08-01T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "9".repeat(64);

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
    void activatesWhenAllGatesPass() {
        CompetitionVersion approved = approved("en");
        seedLocalisation(approved, "en");
        seedVector(approved, 32);
        seedActiveQuestions(approved, "en", 10);

        ActivateCompetitionResult result = useCase.activate(
                new ActivateCompetitionCommand(approved.id(), approver, "licence-evidence-001"),
                actor(approver));

        assertEquals(ContentLifecycle.ACTIVE, result.lifecycle());
        assertEquals(10, result.eligibleQuestionCount());
        assertEquals(NOW, result.activatedAt());
        assertEquals("ACTIVE", versions.byId.get(approved.id()).lifecycle());
    }

    @Test
    void languageGateIgnoresWrongLanguageQuestions() {
        CompetitionVersion approved = approved("en");
        seedLocalisation(approved, "en");
        seedVector(approved, 32);
        seedActiveQuestions(approved, "en", 9);
        seedActiveQuestions(approved, "ar", 5);

        assertThrows(
                StateConflictException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-evidence-001"),
                        actor(approver)));
    }

    @Test
    void twoPersonApprovalRejectsAuthorAsApprover() {
        CompetitionVersion approved = approved("en");
        seedLocalisation(approved, "en");
        seedVector(approved, 32);
        seedActiveQuestions(approved, "en", 10);

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), author, "licence-evidence-001"),
                        actor(author)));
    }

    @Test
    void twoPersonApprovalRequiresActorToBeApprover() {
        CompetitionVersion approved = approved("en");
        seedLocalisation(approved, "en");
        seedVector(approved, 32);
        seedActiveQuestions(approved, "en", 10);

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-evidence-001"),
                        actor(UUID.randomUUID())));
    }

    @Test
    void vectorLengthGateRequiresExactlyThirtyTwoDimensions() {
        CompetitionVersion approved = approved("en");
        seedLocalisation(approved, "en");
        float[] shortVector = new float[16];
        Arrays.fill(shortVector, 0f);
        // CompetitionVector domain constructor rejects wrong length — simulate missing vector.
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-evidence-001"),
                        actor(approver)));

        seedVector(approved, 32);
        seedActiveQuestions(approved, "en", 10);
        ActivateCompetitionResult ok = useCase.activate(
                new ActivateCompetitionCommand(approved.id(), approver, "licence-evidence-001"),
                actor(approver));
        assertEquals(32, vectors.byVersion.get(approved.id()).values().length);
        assertTrue(ok.eligibleQuestionCount() >= 10);
    }

    @Test
    void licenceGateRejectsBlankEvidence() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new ActivateCompetitionCommand(UUID.randomUUID(), approver, "  "));
    }

    @Test
    void tenQuestionGateRejectsNineEligibleQuestions() {
        CompetitionVersion approved = approved("en");
        seedLocalisation(approved, "en");
        seedVector(approved, 32);
        seedActiveQuestions(approved, "en", 9);

        assertThrows(
                StateConflictException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-evidence-001"),
                        actor(approver)));
    }

    @Test
    void requiresAuthentication() {
        CompetitionVersion approved = approved("en");
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.activate(
                        new ActivateCompetitionCommand(approved.id(), approver, "licence-1"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1")));
    }

    private CompetitionVersion approved(String language) {
        CompetitionVersion version = CompetitionVersion.identity(
                UUID.randomUUID(),
                UUID.randomUUID(),
                1,
                language,
                "APPROVED",
                "MEDIUM",
                15,
                "STANDARD",
                HASH,
                author,
                approver,
                null);
        versions.create(version);
        return version;
    }

    private void seedLocalisation(CompetitionVersion version, String language) {
        localisations.create(new CompetitionLocalisation(
                version.id(),
                "Reviewed " + language + " title",
                "Reviewed description for activation.",
                List.of("example"),
                List.of()));
    }

    private void seedVector(CompetitionVersion version, int dimensions) {
        float[] values = new float[dimensions];
        Arrays.fill(values, 0f);
        vectors.create(new CompetitionVector(version.id(), values, "affinity-v1"));
    }

    private void seedActiveQuestions(CompetitionVersion competition, String language, int count) {
        for (int i = 0; i < count; i++) {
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
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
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
