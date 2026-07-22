package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.application.RecordQuestionExposureUseCase.RecordExposureCommand;
import com.minduel.catalogue.application.RecordQuestionExposureUseCase.RecordExposureResult;
import com.minduel.catalogue.application.port.RoundExistencePort;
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

final class RecordQuestionExposureUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-07-31T17:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "1".repeat(64);

    private InMemoryExposures exposures;
    private InMemoryQuestions questions;
    private FakeRounds rounds;
    private RecordQuestionExposureUseCase useCase;
    private UUID accountId;
    private UUID author;
    private UUID approver;
    private UUID questionVersionId;
    private UUID battleId;

    @BeforeEach
    void setUp() {
        exposures = new InMemoryExposures();
        questions = new InMemoryQuestions();
        rounds = new FakeRounds();
        useCase = new RecordQuestionExposureUseCase(exposures, questions, rounds, CLOCK);
        accountId = UUID.randomUUID();
        author = UUID.randomUUID();
        approver = UUID.randomUUID();
        battleId = UUID.randomUUID();
        QuestionVersion question = QuestionVersion.identity(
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
                NOW.minusSeconds(100));
        questionVersionId = question.id();
        questions.create(question);
    }

    @Test
    void recordsExposureOnlyAfterRoundCreated() {
        rounds.allow(battleId, questionVersionId);
        RecordExposureResult result = useCase.record(
                new RecordExposureCommand(accountId, questionVersionId, battleId), actor(accountId));
        assertTrue(result.created());
        assertEquals(questionVersionId, result.questionVersionId());
        assertEquals(battleId, result.battleId());
        assertEquals(NOW, result.exposedAt());
        assertEquals(1, exposures.rows.size());
    }

    @Test
    void rejectsWhenRoundNotYetCreated() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.record(
                        new RecordExposureCommand(accountId, questionVersionId, battleId),
                        actor(accountId)));
        assertTrue(exposures.rows.isEmpty());
    }

    @Test
    void isIdempotentForSameAccountQuestionBattle() {
        rounds.allow(battleId, questionVersionId);
        RecordExposureResult first = useCase.record(
                new RecordExposureCommand(accountId, questionVersionId, battleId), actor(accountId));
        RecordExposureResult second = useCase.record(
                new RecordExposureCommand(accountId, questionVersionId, battleId), actor(accountId));
        assertTrue(first.created());
        assertFalse(second.created());
        assertEquals(first.exposureId(), second.exposureId());
        assertEquals(1, exposures.rows.size());
    }

    @Test
    void recentExposureFilteringSupportsSelectionExclusion() {
        rounds.allow(battleId, questionVersionId);
        useCase.record(new RecordExposureCommand(accountId, questionVersionId, battleId), actor(accountId));

        UUID otherQuestion = UUID.randomUUID();
        questions.create(QuestionVersion.identity(
                otherQuestion,
                UUID.randomUUID(),
                1,
                "en",
                "ACTIVE",
                "MEDIUM",
                "STANDARD",
                "guidance",
                "src",
                "lic",
                HASH,
                author,
                approver,
                NOW));
        UUID otherBattle = UUID.randomUUID();
        rounds.allow(otherBattle, otherQuestion);
        // Older exposure outside window
        exposures.record(new QuestionExposure(
                UUID.randomUUID(),
                accountId,
                otherQuestion,
                otherBattle,
                NOW.minus(Duration.ofDays(45))));

        Set<UUID> recent = useCase.recentExposedQuestionVersionIds(accountId, 50, Duration.ofDays(30));
        assertTrue(recent.contains(questionVersionId));
        assertFalse(recent.contains(otherQuestion));
        assertTrue(useCase.isRecentlyExposed(accountId, questionVersionId));
        assertFalse(useCase.isRecentlyExposed(accountId, otherQuestion));
    }

    @Test
    void rejectsForeignAccountAndMissingQuestion() {
        rounds.allow(battleId, questionVersionId);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.record(
                        new RecordExposureCommand(accountId, questionVersionId, battleId),
                        actor(UUID.randomUUID())));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.record(
                        new RecordExposureCommand(accountId, UUID.randomUUID(), battleId),
                        actor(accountId)));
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
