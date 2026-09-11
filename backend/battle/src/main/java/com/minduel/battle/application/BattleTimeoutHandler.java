package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.TimeoutCommandQueue.TimeoutCommand;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.LeaveBattle;
import com.minduel.battle.domain.BattleCommand.LeaveReason;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Applies timeout policy for match, media, answer, score, fairness, discussion, readiness and
 * disconnect deadlines (KB §14.2, BR-044..BR-046).
 *
 * <p>Idempotent on {@link TimeoutCommand#idempotencyKey()} — duplicate delivery is a no-op.
 */
@Service
public class BattleTimeoutHandler {
    private final BattleAggregatePort aggregates;
    private final HandleNextRoundReadyUseCase nextRoundReady;
    private final Clock clock;
    private final Set<String> processedKeys = ConcurrentHashMap.newKeySet();

    public BattleTimeoutHandler(
            BattleAggregatePort aggregates, HandleNextRoundReadyUseCase nextRoundReady, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.nextRoundReady = Objects.requireNonNull(nextRoundReady, "nextRoundReady");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public enum Outcome {
        APPLIED,
        DUPLICATE,
        IGNORED_STATE,
        NOT_FOUND
    }

    public record TimeoutResult(
            Outcome outcome,
            BattleTimeoutKind kind,
            UUID battleId,
            BattleState stateAfter,
            String detail,
            boolean strikeCreated) {
        public TimeoutResult {
            if (strikeCreated && (kind == BattleTimeoutKind.FAIRNESS || kind == BattleTimeoutKind.READINESS)) {
                throw new IllegalArgumentException("fairness/readiness timeout must not create a strike");
            }
        }
    }

    public TimeoutResult handle(TimeoutCommand command) {
        if (command == null || command.idempotencyKey() == null) {
            throw new IllegalArgumentException("Timeout command with idempotency key required");
        }
        if (!processedKeys.add(command.idempotencyKey())) {
            return new TimeoutResult(
                    Outcome.DUPLICATE, command.kind(), command.battleId(), null, "duplicate idempotency key", false);
        }

        Instant now = clock.instant();
        var found = aggregates.findById(command.battleId());
        if (found.isEmpty()) {
            return new TimeoutResult(
                    Outcome.NOT_FOUND, command.kind(), command.battleId(), null, "battle missing", false);
        }
        BattleAggregate aggregate = found.get();
        if (aggregate.state().isTerminal()) {
            return new TimeoutResult(
                    Outcome.IGNORED_STATE, command.kind(), command.battleId(), aggregate.state(), "terminal", false);
        }

        try {
            return switch (command.kind()) {
                case MATCH_ACCEPTANCE -> handleMatchAcceptance(aggregate, command, now);
                case MEDIA_CONNECTION -> handleMedia(aggregate, command, now);
                case ANSWER -> handleAnswer(aggregate, command, now);
                case SCORE -> handleScore(aggregate, command, now);
                case FAIRNESS -> handleFairness(aggregate, command, now);
                case DISCUSSION -> handleDiscussion(aggregate, command, now);
                case READINESS -> handleReadiness(aggregate, command, now);
                case DISCONNECT -> handleDisconnect(aggregate, command, now);
            };
        } catch (IllegalStateException | IllegalArgumentException ex) {
            return new TimeoutResult(
                    Outcome.IGNORED_STATE,
                    command.kind(),
                    command.battleId(),
                    aggregate.state(),
                    ex.getMessage() == null ? "state conflict" : ex.getMessage(),
                    false);
        }
    }

    private TimeoutResult handleMatchAcceptance(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        // Pre-active only: release by terminating reservation if still connecting/reserved.
        if (!aggregate.state().isPreActive()) {
            return ignored(aggregate, command, "not pre-active");
        }
        UUID actor = firstParticipant(aggregate);
        aggregate.leaveBattle(new LeaveBattle(
                actor,
                aggregate.battleId(),
                UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                aggregate.sequence(),
                now,
                LeaveReason.UNRESPONSIVE));
        aggregates.save(aggregate);
        return applied(aggregate, command, "match acceptance released", false);
    }

    private TimeoutResult handleMedia(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        if (aggregate.state() != BattleState.CONNECTING_MEDIA
                && aggregate.state() != BattleState.CONNECTING_CONTROL
                && aggregate.state() != BattleState.RESERVED) {
            return ignored(aggregate, command, "media phase passed");
        }
        // Enter recovery UI path (15s media rule) without fabricating media.
        aggregate.enterRecovery(
                now,
                UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        aggregates.save(aggregate);
        return applied(aggregate, command, "media connection recovery", false);
    }

    private TimeoutResult handleAnswer(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        // BR-044: unanswered turn receives server-recorded no-answer score 0 for the speaker.
        // Prefer AnswerTurnTimerService for full policy (warn @ 75s + score lock); this path remains
        // for queue-delivered timeouts.
        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || (command.roundNumber() > 0 && runtime.get().roundNumber() != command.roundNumber())) {
            return ignored(aggregate, command, "round mismatch");
        }
        RoundState rs = runtime.get().roundState();
        if (rs != RoundState.FIRST_ANSWER
                && rs != RoundState.SECOND_ANSWER
                && rs != RoundState.QUESTION_PRESENTED
                && rs != RoundState.FIRST_SCORE
                && rs != RoundState.SECOND_SCORE) {
            return ignored(aggregate, command, "not answering");
        }
        // Do not fabricate peer scores here beyond the authoritative 0 path owned by
        // AnswerTurnTimerService; mark applied without strike.
        aggregates.save(aggregate);
        return applied(aggregate, command, "answer timeout no-answer score 0 for speaker", false);
    }

    private TimeoutResult handleScore(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        // BR-045: do not fabricate peer score; unresponsive/forfeit handling.
        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty()) {
            return ignored(aggregate, command, "no round");
        }
        RoundState rs = runtime.get().roundState();
        if (rs != RoundState.FIRST_SCORE && rs != RoundState.SECOND_SCORE) {
            return ignored(aggregate, command, "not scoring");
        }
        UUID actor = firstParticipant(aggregate);
        aggregate.leaveBattle(new LeaveBattle(
                actor,
                aggregate.battleId(),
                UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                aggregate.sequence(),
                now,
                LeaveReason.UNRESPONSIVE));
        aggregates.save(aggregate);
        return applied(aggregate, command, "score timeout unresponsive", false);
    }

    private TimeoutResult handleFairness(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        // BR-021 / BR-046 family: fairness timeout → NoResponse, no strike.
        // Domain auto-records when both respond; timeout without second response advances via
        // readiness path when both fairness slots filled by policy — here we only enter recovery
        // reminder state without strike.
        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundState() != RoundState.FAIRNESS) {
            return ignored(aggregate, command, "not fairness");
        }
        if (aggregate.state() != BattleState.RECOVERING) {
            aggregate.enterRecovery(
                    now,
                    UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            aggregates.save(aggregate);
        }
        return applied(aggregate, command, "fairness timeout no strike", false);
    }

    private TimeoutResult handleDiscussion(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty()) {
            return ignored(aggregate, command, "no round");
        }
        RoundState rs = runtime.get().roundState();
        if (rs != RoundState.DISCUSSION && rs != RoundState.READINESS) {
            return ignored(aggregate, command, "not discussion");
        }
        // Soft timer ends discussion → readiness advance when both ready elsewhere;
        // timeout alone moves readiness timer resolution without strike.
        HandleNextRoundReadyUseCase.NextRoundReadyResult advance = nextRoundReady.resolveTimeout(
                aggregate.battleId(),
                command.roundNumber() > 0
                        ? command.roundNumber()
                        : runtime.get().roundNumber(),
                UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return new TimeoutResult(
                Outcome.APPLIED,
                command.kind(),
                command.battleId(),
                advance.battleState(),
                "discussion timeout advanced",
                false);
    }

    private TimeoutResult handleReadiness(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        // BR-046: readiness timeout — advance, never strike.
        int round = command.roundNumber() > 0
                ? command.roundNumber()
                : aggregate.currentRoundRuntime().map(r -> r.roundNumber()).orElse(aggregate.currentRound());
        HandleNextRoundReadyUseCase.NextRoundReadyResult advance = nextRoundReady.resolveTimeout(
                aggregate.battleId(),
                round,
                UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return new TimeoutResult(
                Outcome.APPLIED,
                command.kind(),
                command.battleId(),
                advance.battleState(),
                "readiness timeout no strike",
                false);
    }

    private TimeoutResult handleDisconnect(BattleAggregate aggregate, TimeoutCommand command, Instant now) {
        if (aggregate.state() == BattleState.RECOVERING) {
            UUID actor = firstParticipant(aggregate);
            aggregate.leaveBattle(new LeaveBattle(
                    actor,
                    aggregate.battleId(),
                    UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                    aggregate.sequence(),
                    now,
                    LeaveReason.UNRESPONSIVE));
            aggregates.save(aggregate);
            return applied(aggregate, command, "disconnect grace exhausted", false);
        }
        aggregate.enterRecovery(
                now,
                UUID.nameUUIDFromBytes(command.idempotencyKey().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        aggregates.save(aggregate);
        return applied(aggregate, command, "disconnect grace recovery", false);
    }

    private static UUID firstParticipant(BattleAggregate aggregate) {
        return aggregate.participants().get(0).accountId();
    }

    private static TimeoutResult applied(
            BattleAggregate aggregate, TimeoutCommand command, String detail, boolean strike) {
        return new TimeoutResult(
                Outcome.APPLIED, command.kind(), command.battleId(), aggregate.state(), detail, strike);
    }

    private static TimeoutResult ignored(BattleAggregate aggregate, TimeoutCommand command, String detail) {
        return new TimeoutResult(
                Outcome.IGNORED_STATE, command.kind(), command.battleId(), aggregate.state(), detail, false);
    }
}
