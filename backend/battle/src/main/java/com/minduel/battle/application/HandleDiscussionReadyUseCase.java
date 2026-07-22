package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.RoundState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Tracks discussion readiness and mutual extension up to 180 seconds (KB §14.2 / FR-027).
 *
 * <ul>
 *   <li>Soft discussion timer: 60 seconds
 *   <li>Mutual extension (both participants request): deadline extended to at most 180 seconds from
 *       discussion start
 *   <li>{@code ready=true} records discussion end / readiness for the actor
 * </ul>
 */
@Service
public class HandleDiscussionReadyUseCase {
    public static final Duration DISCUSSION_SOFT = BattleAggregate.DEFAULT_DISCUSSION_SOFT;
    public static final Duration DISCUSSION_MAX = BattleAggregate.DEFAULT_DISCUSSION_MAX;

    private final BattleAggregatePort aggregates;
    private final BattleRoundRepository rounds;
    private final Clock clock;

    public HandleDiscussionReadyUseCase(
            BattleAggregatePort aggregates, BattleRoundRepository rounds, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record DiscussionReadyCommand(
            UUID battleId,
            int roundNumber,
            boolean ready,
            boolean requestExtension,
            UUID clientCommandId,
            long expectedSequence) {
        public DiscussionReadyCommand {
            Objects.requireNonNull(battleId, "battleId");
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    public record DiscussionReadyResult(
            UUID battleId,
            int roundNumber,
            boolean actorReady,
            boolean extensionRequestedByActor,
            boolean mutualExtensionApplied,
            Instant discussionDeadline,
            Duration maxDiscussionDuration,
            RoundState roundState,
            int readinessCount,
            List<BattleEvent> events) {
        public DiscussionReadyResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            Objects.requireNonNull(maxDiscussionDuration, "maxDiscussionDuration");
        }
    }

    public DiscussionReadyResult handle(DiscussionReadyCommand command, ActorContext actor) {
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
        if (rs != RoundState.DISCUSSION && rs != RoundState.READINESS) {
            throw new StateConflictException();
        }

        boolean mutualExtension = false;
        Instant discussionDeadline = runtime.get().discussionDeadline();
        try {
            if (command.requestExtension()) {
                int before = runtime.get().discussionExtensionRequests().size();
                discussionDeadline =
                        aggregate.requestDiscussionExtension(command.roundNumber(), accountId, now);
                mutualExtension = before < 2
                        && aggregate.currentRoundRuntime()
                                        .orElseThrow()
                                        .discussionExtensionRequests()
                                        .size()
                                >= 2;
            }
            if (command.ready()) {
                aggregate.discussionReady(new DiscussionReady(
                        accountId,
                        command.battleId(),
                        command.clientCommandId(),
                        command.expectedSequence(),
                        now,
                        command.roundNumber()));
            } else if (!command.requestExtension()) {
                throw new StateConflictException();
            }
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new StateConflictException();
        }

        var after = aggregate.currentRoundRuntime().orElseThrow();
        discussionDeadline = after.discussionDeadline() != null ? after.discussionDeadline() : discussionDeadline;

        Instant finalDeadline = discussionDeadline;
        rounds.findByBattleAndRoundNumber(command.battleId(), command.roundNumber())
                .ifPresent(round -> rounds.transition(
                        round.id(),
                        round.state(),
                        after.roundState() == RoundState.READINESS ? "READY" : "DISCUSSION",
                        round.startedAt() == null ? now : round.startedAt(),
                        null,
                        round.answerDeadline(),
                        round.scoreDeadline(),
                        round.fairnessDeadline(),
                        finalDeadline,
                        after.readinessDeadline() != null
                                ? after.readinessDeadline()
                                : round.readinessDeadline()));

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();

        return new DiscussionReadyResult(
                command.battleId(),
                command.roundNumber(),
                command.ready()
                        || after.readinessAccounts().contains(accountId),
                command.requestExtension(),
                mutualExtension,
                discussionDeadline,
                DISCUSSION_MAX,
                after.roundState(),
                after.readinessAccounts().size(),
                events);
    }
}
