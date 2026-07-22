package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleEvent.AnswerTurnStarted;
import com.minduel.battle.domain.BattleRound;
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
 * Handles answer-started only for the designated speaker in an active answer phase (KB §14.2 /
 * §14.3). Starts the authoritative 90-second answer deadline.
 */
@Service
public class HandleAnswerStartedUseCase {
    public static final Duration ANSWER_DEADLINE = BattleAggregate.DEFAULT_ANSWER_TIMER;

    private final BattleAggregatePort aggregates;
    private final BattleRoundRepository rounds;
    private final Clock clock;

    public HandleAnswerStartedUseCase(
            BattleAggregatePort aggregates, BattleRoundRepository rounds, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record AnswerStartedCommand(
            UUID battleId,
            int roundNumber,
            UUID answerTurnId,
            UUID clientCommandId,
            long expectedSequence) {
        public AnswerStartedCommand {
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

    public record AnswerStartedResult(
            UUID battleId,
            int roundNumber,
            ParticipantSeat speakerSeat,
            Instant answerDeadline,
            Duration answerDuration,
            RoundState roundState,
            List<BattleEvent> events) {
        public AnswerStartedResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            Objects.requireNonNull(answerDeadline, "answerDeadline");
            Objects.requireNonNull(answerDuration, "answerDuration");
        }
    }

    public AnswerStartedResult handle(AnswerStartedCommand command, ActorContext actor) {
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

        // Pre-validate designated speaker before aggregate applies (clearer API errors).
        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != command.roundNumber()) {
            throw new StateConflictException();
        }
        RoundState rs = runtime.get().roundState();
        boolean firstPhase =
                rs == RoundState.QUESTION_PRESENTED || rs == RoundState.FIRST_ANSWER;
        boolean secondPhase = rs == RoundState.FIRST_SCORE || rs == RoundState.SECOND_ANSWER;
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
            aggregate.answerStarted(new AnswerStarted(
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

        Instant deadline = now.plus(ANSWER_DEADLINE);
        // Persist round answer deadline when round row exists.
        rounds.findByBattleAndRoundNumber(command.battleId(), command.roundNumber())
                .ifPresent(round -> rounds.transition(
                        round.id(),
                        round.state(),
                        "ANSWERING",
                        round.startedAt() == null ? now : round.startedAt(),
                        null,
                        deadline,
                        round.scoreDeadline(),
                        round.fairnessDeadline(),
                        round.discussionDeadline(),
                        round.readinessDeadline()));

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();
        Instant eventDeadline = events.stream()
                .filter(e -> e instanceof AnswerTurnStarted)
                .map(e -> ((AnswerTurnStarted) e).answerDeadline())
                .findFirst()
                .orElse(deadline);

        return new AnswerStartedResult(
                command.battleId(),
                command.roundNumber(),
                expectedSpeaker,
                eventDeadline,
                ANSWER_DEADLINE,
                aggregate.currentRoundRuntime().orElseThrow().roundState(),
                events);
    }
}
