package com.minduel.catalogue.application;

import com.minduel.catalogue.application.port.RoundExistencePort;
import com.minduel.catalogue.domain.QuestionExposure;
import com.minduel.catalogue.domain.QuestionExposureRepository;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only question exposure recording (KB BR-015). Writes only after a battle round using the
 * question has been created; supports recent-exposure filtering for selection.
 */
@Service
public class RecordQuestionExposureUseCase {
    public static final int DEFAULT_RECENT_LIMIT = 50;
    public static final int MAX_RECENT_LIMIT = 1000;
    public static final Duration DEFAULT_RECENT_WINDOW = Duration.ofDays(30);

    private final QuestionExposureRepository exposures;
    private final QuestionVersionRepository questionVersions;
    private final RoundExistencePort rounds;
    private final Clock clock;

    public RecordQuestionExposureUseCase(
            QuestionExposureRepository exposures,
            QuestionVersionRepository questionVersions,
            RoundExistencePort rounds,
            Clock clock) {
        this.exposures = Objects.requireNonNull(exposures, "exposures");
        this.questionVersions = Objects.requireNonNull(questionVersions, "questionVersions");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record RecordExposureCommand(
            UUID accountId, UUID questionVersionId, UUID battleId) {
        public RecordExposureCommand {
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(questionVersionId, "questionVersionId");
            Objects.requireNonNull(battleId, "battleId");
        }
    }

    public record RecordExposureResult(
            UUID exposureId, UUID questionVersionId, UUID battleId, Instant exposedAt, boolean created) {}

    public RecordExposureResult record(RecordExposureCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Exposure command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        if (!actor.accountId().orElseThrow().equals(command.accountId())) {
            throw new ObjectForbiddenException();
        }
        RecordExposureResult result = recordAfterRoundCreated(command, actor);
        if (result == null || result.exposureId() == null || result.exposedAt() == null) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public RecordExposureResult recordAfterRoundCreated(
            RecordExposureCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");

        QuestionVersion question = questionVersions
                .findById(command.questionVersionId())
                .orElseThrow(ObjectForbiddenException::new);

        // Exposure only after the battle round that uses this question version exists.
        if (!rounds.isRoundCreatedForQuestion(command.battleId(), question.id())) {
            throw new ObjectForbiddenException();
        }

        // Idempotent per account/question/battle uniqueness.
        var existing = exposures.find(command.accountId(), command.questionVersionId(), command.battleId());
        if (existing.isPresent()) {
            QuestionExposure prior = existing.get();
            return new RecordExposureResult(
                    prior.id(), prior.questionVersionId(), prior.battleId(), prior.exposedAt(), false);
        }

        Instant now = clock.instant();
        QuestionExposure saved = exposures.record(new QuestionExposure(
                UUID.randomUUID(),
                command.accountId(),
                command.questionVersionId(),
                command.battleId(),
                now));
        return new RecordExposureResult(
                saved.id(), saved.questionVersionId(), saved.battleId(), saved.exposedAt(), true);
    }

    /**
     * Returns question version ids the account has been exposed to recently (for selection
     * exclusion when alternatives exist — KB BR-015).
     */
    @Transactional(readOnly = true)
    public Set<UUID> recentExposedQuestionVersionIds(UUID accountId, int limit, Duration window) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(window, "window");
        if (limit < 1 || limit > MAX_RECENT_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_RECENT_LIMIT);
        }
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("window must be positive");
        }
        Instant cutoff = clock.instant().minus(window);
        List<QuestionExposure> recent = exposures.findRecentByAccount(accountId, limit);
        return recent.stream()
                .filter(e -> !e.exposedAt().isBefore(cutoff))
                .map(QuestionExposure::questionVersionId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    @Transactional(readOnly = true)
    public Set<UUID> recentExposedQuestionVersionIds(UUID accountId) {
        return recentExposedQuestionVersionIds(accountId, DEFAULT_RECENT_LIMIT, DEFAULT_RECENT_WINDOW);
    }

    /** True when the candidate should be skipped because of recent exposure. */
    @Transactional(readOnly = true)
    public boolean isRecentlyExposed(UUID accountId, UUID questionVersionId) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(questionVersionId, "questionVersionId");
        return recentExposedQuestionVersionIds(accountId).contains(questionVersionId);
    }
}
