package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.CompetitionOptionsPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.CastCompetitionVote;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleState;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Starts competition negotiation after both channels are ready (KB §8.2 / FR-017 / FR-013).
 *
 * <ul>
 *   <li><b>Random mode</b> ({@code competitionVersionId == null}): request four options and enter
 *       {@link BattleState#NEGOTIATING_COMPETITION}
 *   <li><b>Exact competition queue</b> (competition already fixed): skip negotiation and move to
 *       {@link BattleState#PREPARING_ROUNDS}
 * </ul>
 */
@Service
public class StartCompetitionNegotiationUseCase {
    private final BattleAggregatePort aggregates;
    private final CompetitionOptionsPort options;
    private final Clock clock;

    public StartCompetitionNegotiationUseCase(
            BattleAggregatePort aggregates, CompetitionOptionsPort options, Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.options = Objects.requireNonNull(options, "options");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record StartNegotiationCommand(UUID battleId, UUID clientCommandId, long expectedSequence) {
        public StartNegotiationCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    public record NegotiationStartResult(
            UUID battleId,
            BattleState state,
            boolean negotiationSkipped,
            List<UUID> optionCompetitionVersionIds,
            UUID fixedCompetitionVersionId,
            List<BattleEvent> events) {
        public NegotiationStartResult {
            optionCompetitionVersionIds =
                    List.copyOf(Objects.requireNonNull(optionCompetitionVersionIds, "options"));
            events = List.copyOf(Objects.requireNonNull(events, "events"));
        }
    }

    public NegotiationStartResult start(StartNegotiationCommand command, ActorContext actor) {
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

        boolean participant = aggregate.participants().stream()
                .anyMatch(p -> p.accountId().equals(accountId));
        if (!participant) {
            throw new ObjectForbiddenException();
        }

        UUID fixedCompetition = aggregate.competitionVersionId();
        if (fixedCompetition != null) {
            // Exact competition queue: skip four-option negotiation.
            if (aggregate.state() != BattleState.PREPARING_ROUNDS
                    && aggregate.state() != BattleState.ACTIVE) {
                aggregate.castCompetitionVote(new CastCompetitionVote(
                        accountId,
                        command.battleId(),
                        command.clientCommandId(),
                        command.expectedSequence(),
                        now,
                        fixedCompetition));
            }
            aggregates.save(aggregate);
            return new NegotiationStartResult(
                    command.battleId(),
                    aggregate.state(),
                    true,
                    List.of(),
                    fixedCompetition,
                    aggregate.pullEvents());
        }

        // Random mode: request four options and enter negotiation.
        List<BattleParticipant> seats = aggregate.participants();
        UUID accountA = seats.stream()
                .filter(p -> "A".equals(p.seat()))
                .map(BattleParticipant::accountId)
                .findFirst()
                .orElseThrow(StateConflictException::new);
        UUID accountB = seats.stream()
                .filter(p -> "B".equals(p.seat()))
                .map(BattleParticipant::accountId)
                .findFirst()
                .orElseThrow(StateConflictException::new);

        List<UUID> four = options.requestFourOptions(
                command.battleId(), accountA, accountB, aggregate.language());
        if (four.isEmpty() || four.size() > 4) {
            throw new StateConflictException();
        }

        aggregate.beginCompetitionNegotiation(now, actor.correlationId());
        aggregates.save(aggregate);

        return new NegotiationStartResult(
                command.battleId(),
                aggregate.state(),
                false,
                four,
                null,
                aggregate.pullEvents());
    }
}
