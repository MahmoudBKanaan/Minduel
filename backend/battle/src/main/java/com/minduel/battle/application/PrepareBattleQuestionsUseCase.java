package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleQuestionPreparationPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Persists exactly ten question versions and creates ten round rows before round one (KB §12.4 /
 * §14.1).
 */
@Service
public class PrepareBattleQuestionsUseCase {
    private final BattleAggregatePort aggregates;
    private final BattleQuestionPreparationPort questionPreparation;
    private final BattleRoundRepository rounds;
    private final Clock clock;

    public PrepareBattleQuestionsUseCase(
            BattleAggregatePort aggregates,
            BattleQuestionPreparationPort questionPreparation,
            BattleRoundRepository rounds,
            Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.questionPreparation = Objects.requireNonNull(questionPreparation, "questionPreparation");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record PrepareQuestionsCommand(UUID battleId, UUID clientCommandId) {
        public PrepareQuestionsCommand {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(clientCommandId, "clientCommandId");
        }
    }

    public record PrepareQuestionsResult(
            UUID battleId,
            BattleState state,
            int currentRound,
            List<UUID> questionVersionIds,
            List<UUID> roundIds,
            List<BattleEvent> events) {
        public PrepareQuestionsResult {
            questionVersionIds = List.copyOf(Objects.requireNonNull(questionVersionIds, "questions"));
            roundIds = List.copyOf(Objects.requireNonNull(roundIds, "roundIds"));
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            if (questionVersionIds.size() != 10 || roundIds.size() != 10) {
                throw new IllegalArgumentException("exactly ten questions and rounds required");
            }
        }
    }

    public PrepareQuestionsResult prepare(PrepareQuestionsCommand command, ActorContext actor) {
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

        if (aggregate.competitionVersionId() == null) {
            throw new StateConflictException();
        }
        if (aggregate.state() != BattleState.PREPARING_ROUNDS
                && aggregate.state() != BattleState.NEGOTIATING_COMPETITION) {
            throw new StateConflictException();
        }

        // Idempotent: if rounds already exist for this battle, do not regenerate.
        List<BattleRound> existing = rounds.findBattleRounds(command.battleId());
        if (existing.size() == 10 && aggregate.state() == BattleState.ACTIVE) {
            return new PrepareQuestionsResult(
                    command.battleId(),
                    aggregate.state(),
                    aggregate.currentRound(),
                    aggregate.questionVersionIds(),
                    existing.stream().map(BattleRound::id).toList(),
                    List.of());
        }
        if (!existing.isEmpty()) {
            throw new StateConflictException();
        }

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

        List<UUID> ten = questionPreparation.prepareTenQuestionVersions(
                command.battleId(),
                aggregate.competitionVersionId(),
                aggregate.language(),
                accountA,
                accountB);
        if (ten.size() != 10 || ten.stream().distinct().count() != 10) {
            throw new StateConflictException();
        }

        aggregate.prepareRounds(ten, now, actor.correlationId());

        List<UUID> roundIds = new ArrayList<>(10);
        for (int i = 0; i < 10; i++) {
            int roundNumber = i + 1;
            ParticipantSeat first = ParticipantSeat.firstSpeakerForRound(roundNumber);
            BattleRound round = new BattleRound(
                    UUID.randomUUID(),
                    command.battleId(),
                    roundNumber,
                    ten.get(i),
                    first.name(),
                    roundNumber == 1 ? "PENDING" : "PENDING",
                    roundNumber == 1 ? now : null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null);
            BattleRound saved = rounds.create(round);
            roundIds.add(saved.id());
        }

        aggregates.save(aggregate);
        return new PrepareQuestionsResult(
                command.battleId(),
                aggregate.state(),
                aggregate.currentRound(),
                ten,
                roundIds,
                aggregate.pullEvents());
    }
}
