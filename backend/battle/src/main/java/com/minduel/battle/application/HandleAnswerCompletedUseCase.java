package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleEvent.AnswerTurnCompleted;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Completes the current answer turn once and transitions to opponent score entry (KB §14.2 / §14.3).
 *
 * <p>Only the designated speaker in an active answer phase may complete; the round moves to
 * {@link RoundState#FIRST_SCORE} or {@link RoundState#SECOND_SCORE}.
 */
@Service
public class HandleAnswerCompletedUseCase {
    /** Peer-score submission window after answer complete (KB §14.2). */
    public static final Duration SCORE_DEADLINE = Duration.ofSeconds(30);

    private final BattleAggregatePort aggregates;
    private final BattleRoundRepository rounds;
    private final Clock clock;

    public HandleAnswerCompletedUseCase(
            BattleAggregatePort aggregates, BattleRoundRepository rounds, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record AnswerCompletedCommand(
            UUID battleId,
            int roundNumber,
            UUID answerTurnId,
            UUID clientCommandId,
            long expectedSequence) {
        public AnswerCompletedCommand {
            Objects.requireNonNull(battleId, "battleId");
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(answerTurnId, "answerTurnId");
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    public record AnswerCompletedResult(
            UUID battleId,
            int roundNumber,
            ParticipantSeat completedSpeakerSeat,
            RoundState roundState,
            Instant scoreDeadline,
            List<BattleEvent> events) {
        public AnswerCompletedResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            Objects.requireNonNull(scoreDeadline, "scoreDeadline");
            Objects.requireNonNull(roundState, "roundState");
        }
    }

    public AnswerCompletedResult handle(AnswerCompletedCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();

        BattleAggregate aggregate = aggregates
                .findById(command.battleId())
                .orElseThrow(ObjectForbiddenException::new);

        if (aggregate.state() != BattleState.ACTIVE && aggregate.state() != BattleState.RECOVERING) {
            throw new StateConflictException();
        }

        boolean participant = aggregate.participants().stream()
                .anyMatch(p -> p.accountId().equals(accountId));
        if (!participant) {
            throw new ObjectForbiddenException();
        }

        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != command.roundNumber()) {
            throw new StateConflictException();
        }
        RoundState rs = runtime.get().roundState();
        boolean firstPhase = rs == RoundState.FIRST_ANSWER;
        boolean secondPhase = rs == RoundState.SECOND_ANSWER;
        if (!firstPhase && !secondPhase) {
            throw new StateConflictException();
        }
        ParticipantSeat expectedSpeaker = firstPhase
                ? ParticipantSeat.firstSpeakerForRound(command.roundNumber())
                : ParticipantSeat.secondSpeakerForRound(command.roundNumber());
        ParticipantSeat actorSeat = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .map(p -> ParticipantSeat.parse(p.seat()))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);
        if (actorSeat != expectedSpeaker) {
            throw new StateConflictException();
        }

        try {
            aggregate.answerCompleted(new AnswerCompleted(
                    accountId,
                    command.battleId(),
                    command.clientCommandId(),
                    command.expectedSequence(),
                    now,
                    command.roundNumber(),
                    command.answerTurnId()));
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new StateConflictException();
        }

        Instant scoreDeadline = now.plus(SCORE_DEADLINE);
        rounds.findByBattleAndRoundNumber(command.battleId(), command.roundNumber())
                .ifPresent(round -> rounds.transition(
                        round.id(),
                        round.state(),
                        "SCORING",
                        round.startedAt() == null ? now : round.startedAt(),
                        null,
                        round.answerDeadline(),
                        scoreDeadline,
                        round.fairnessDeadline(),
                        round.discussionDeadline(),
                        round.readinessDeadline()));

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();
        RoundState next = aggregate.currentRoundRuntime().orElseThrow().roundState();
        if (next != RoundState.FIRST_SCORE && next != RoundState.SECOND_SCORE) {
            throw new StateConflictException();
        }
        boolean completedEvent =
                events.stream().anyMatch(e -> e instanceof AnswerTurnCompleted) || events.isEmpty();
        if (!completedEvent && events.isEmpty()) {
            // idempotent duplicate may yield empty events
        }

        return new AnswerCompletedResult(
                command.battleId(),
                command.roundNumber(),
                expectedSpeaker,
                next,
                scoreDeadline,
                events);
    }
}
