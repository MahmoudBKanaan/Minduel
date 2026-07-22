package com.minduel.battle.application;

import com.minduel.battle.application.BattleResultCalculator.CalculationInput;
import com.minduel.battle.application.BattleResultCalculator.CalculationResult;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.ProgressionAwardPort;
import com.minduel.battle.application.port.ProgressionAwardPort.ProgressionSnapshot;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleResult;
import com.minduel.battle.domain.BattleResultRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.ParticipantSeat;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finalises a completed battle once (KB FR-033 / §14.5 / D-017).
 *
 * <p>In one transaction: calculate immutable result, persist it, reveal both final strike totals
 * (result surface only), and invoke progression for the winner.
 */
@Service
public class FinaliseBattleUseCase {
    private final BattleAggregatePort aggregates;
    private final BattleResultRepository results;
    private final BattleResultCalculator calculator;
    private final ProgressionAwardPort progression;
    private final Clock clock;

    public FinaliseBattleUseCase(
            BattleAggregatePort aggregates,
            BattleResultRepository results,
            BattleResultCalculator calculator,
            ProgressionAwardPort progression,
            Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.results = Objects.requireNonNull(results, "results");
        this.calculator = Objects.requireNonNull(calculator, "calculator");
        this.progression = Objects.requireNonNull(progression, "progression");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record FinaliseCommand(
            UUID battleId,
            List<Integer> receivedScoresSeatA,
            List<Integer> receivedScoresSeatB,
            int strikesSeatA,
            int strikesSeatB,
            String scoringRuleVersion,
            String progressionRuleVersion) {
        public FinaliseCommand {
            Objects.requireNonNull(battleId, "battleId");
            receivedScoresSeatA = List.copyOf(Objects.requireNonNull(receivedScoresSeatA, "scoresA"));
            receivedScoresSeatB = List.copyOf(Objects.requireNonNull(receivedScoresSeatB, "scoresB"));
            Objects.requireNonNull(scoringRuleVersion, "scoringRuleVersion");
            Objects.requireNonNull(progressionRuleVersion, "progressionRuleVersion");
        }
    }

    public record FinaliseResult(
            BattleResult battleResult,
            boolean alreadyFinalised,
            int revealedStrikesSeatA,
            int revealedStrikesSeatB,
            ProgressionSnapshot progressionSeatA,
            ProgressionSnapshot progressionSeatB) {}

    @Transactional
    public FinaliseResult finalise(FinaliseCommand command) {
        Objects.requireNonNull(command, "command");
        Instant now = clock.instant();

        Optional<BattleResult> existing = results.findByBattleId(command.battleId());
        if (existing.isPresent()) {
            BattleResult prior = existing.get();
            return new FinaliseResult(
                    prior,
                    true,
                    prior.accountAStrikeTotal(),
                    prior.accountBStrikeTotal(),
                    null,
                    null);
        }

        BattleAggregate aggregate = aggregates
                .findById(command.battleId())
                .orElseThrow(ObjectForbiddenException::new);

        // Allow finalise from ACTIVE after round 10 path or already FINALISING/COMPLETED domain state
        if (aggregate.state().isTerminal() && aggregate.state() != BattleState.COMPLETED) {
            throw new StateConflictException();
        }

        UUID accountA = accountOf(aggregate, ParticipantSeat.A);
        UUID accountB = accountOf(aggregate, ParticipantSeat.B);

        CalculationResult calc = calculator.calculate(new CalculationInput(
                command.battleId(),
                accountA,
                accountB,
                command.receivedScoresSeatA(),
                command.receivedScoresSeatB(),
                command.strikesSeatA(),
                command.strikesSeatB(),
                now,
                command.scoringRuleVersion()));

        BattleResult persisted = results.finalizeResult(calc.battleResult());

        // Final strike totals are revealed only on the result record (not live battle projection)
        int strikesA = persisted.accountAStrikeTotal();
        int strikesB = persisted.accountBStrikeTotal();

        boolean aWins = persisted.winnerAccountId() != null
                && persisted.winnerAccountId().equals(accountA);
        boolean bWins = persisted.winnerAccountId() != null
                && persisted.winnerAccountId().equals(accountB);

        ProgressionSnapshot progA = progression.awardIfWinner(
                command.battleId(), accountA, aWins, command.progressionRuleVersion());
        ProgressionSnapshot progB = progression.awardIfWinner(
                command.battleId(), accountB, bWins, command.progressionRuleVersion());

        if (!aggregate.state().isTerminal()) {
            try {
                aggregate.finalise(now, UUID.randomUUID());
                aggregates.save(aggregate);
            } catch (RuntimeException ignored) {
                // Result is already immutable; aggregate finalise is best-effort if state differs
            }
        }

        return new FinaliseResult(persisted, false, strikesA, strikesB, progA, progB);
    }

    private static UUID accountOf(BattleAggregate aggregate, ParticipantSeat seat) {
        return aggregate.participants().stream()
                .filter(p -> seat.name().equals(p.seat()))
                .map(BattleParticipant::accountId)
                .findFirst()
                .orElseThrow(StateConflictException::new);
    }
}
