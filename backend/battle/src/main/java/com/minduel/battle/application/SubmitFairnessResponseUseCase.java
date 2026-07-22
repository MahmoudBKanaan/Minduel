package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.FairnessVerdict;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleRound;
import com.minduel.battle.domain.BattleRoundRepository;
import com.minduel.battle.domain.BattleState;
import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.domain.FairnessResponseRepository;
import com.minduel.battle.domain.PeerScore;
import com.minduel.battle.domain.PeerScoreRepository;
import com.minduel.battle.domain.RoundState;
import com.minduel.battle.domain.Strike;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Fairness response after simultaneous score reveal (KB §14.4 / BR-020–BR-022).
 *
 * <ul>
 *   <li>Only the owner of the received score may submit
 *   <li>{@code FAIR} → no strike
 *   <li>{@code UNFAIR} → exactly one concealed strike against the scorer
 *   <li>Duplicate final response rejected; command idempotency returns prior result
 * </ul>
 */
@Service
public class SubmitFairnessResponseUseCase {
    private final BattleAggregatePort aggregates;
    private final BattleRoundRepository rounds;
    private final PeerScoreRepository peerScores;
    private final FairnessResponseRepository fairnessResponses;
    private final BattleCommandIdempotencyPort idempotency;
    private final Clock clock;
    /** Concealed strike store (not projected during live battle). */
    private final Map<UUID, List<Strike>> strikesByBattle = new ConcurrentHashMap<>();

    public SubmitFairnessResponseUseCase(
            BattleAggregatePort aggregates,
            BattleRoundRepository rounds,
            PeerScoreRepository peerScores,
            FairnessResponseRepository fairnessResponses,
            BattleCommandIdempotencyPort idempotency,
            Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.rounds = Objects.requireNonNull(rounds, "rounds");
        this.peerScores = Objects.requireNonNull(peerScores, "peerScores");
        this.fairnessResponses = Objects.requireNonNull(fairnessResponses, "fairnessResponses");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record SubmitFairnessCommand(
            UUID battleId,
            int roundNumber,
            FairnessVerdict verdict,
            UUID clientCommandId,
            long expectedSequence) {
        public SubmitFairnessCommand {
            Objects.requireNonNull(battleId, "battleId");
            if (roundNumber < 1 || roundNumber > 10) {
                throw new IllegalArgumentException("roundNumber must be 1..10");
            }
            Objects.requireNonNull(verdict, "verdict");
            Objects.requireNonNull(clientCommandId, "clientCommandId");
            if (expectedSequence < 0) {
                throw new IllegalArgumentException("expectedSequence must be non-negative");
            }
        }
    }

    public record SubmitFairnessResult(
            UUID battleId,
            int roundNumber,
            UUID fairnessResponseId,
            FairnessVerdict verdict,
            boolean strikeCreated,
            UUID strikeAgainstScorerAccountId,
            boolean duplicate,
            boolean finalisedForActor,
            RoundState roundState,
            List<BattleEvent> events) {
        public SubmitFairnessResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
            if (strikeCreated && verdict != FairnessVerdict.UNFAIR) {
                throw new IllegalArgumentException("only UNFAIR creates a strike");
            }
        }
    }

    public SubmitFairnessResult submit(SubmitFairnessCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();

        Optional<String> prior = idempotency.findResult(accountId, command.clientCommandId());
        if (prior.isPresent()) {
            String[] parts = prior.get().split(":");
            return new SubmitFairnessResult(
                    command.battleId(),
                    command.roundNumber(),
                    UUID.fromString(parts[0]),
                    command.verdict(),
                    parts.length > 1 && "strike".equals(parts[1]),
                    null,
                    true,
                    true,
                    RoundState.FAIRNESS,
                    List.of());
        }

        BattleAggregate aggregate = aggregates
                .findById(command.battleId())
                .orElseThrow(ObjectForbiddenException::new);

        if (aggregate.state() != BattleState.ACTIVE && aggregate.state() != BattleState.RECOVERING) {
            throw new StateConflictException();
        }

        BattleParticipant recipient = aggregate.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);

        var runtime = aggregate.currentRoundRuntime();
        if (runtime.isEmpty() || runtime.get().roundNumber() != command.roundNumber()) {
            throw new StateConflictException();
        }
        RoundState rs = runtime.get().roundState();
        // Only after reveal (FAIRNESS phase)
        if (rs != RoundState.FAIRNESS) {
            throw new StateConflictException();
        }

        // Must be received-score owner: scores revealed means each participant received a score
        if (runtime.get().lockedScores().size() < 2) {
            throw new StateConflictException();
        }

        BattleRound roundRow =
                rounds.findByBattleAndRoundNumber(command.battleId(), command.roundNumber()).orElse(null);
        UUID peerScoreId = UUID.randomUUID();
        UUID scorerParticipantId = null;
        UUID scorerAccountId = null;
        if (roundRow != null) {
            List<PeerScore> received = peerScores.findRecipientScores(recipient.id(), roundRow.id());
            if (received.isEmpty()) {
                // Allow aggregate-only path when peer rows not materialised
                peerScoreId = UUID.randomUUID();
            } else {
                PeerScore ps = received.get(0);
                peerScoreId = ps.id();
                scorerParticipantId = ps.scorerParticipantId();
                Optional<FairnessResponse> existing = fairnessResponses.findByPeerScoreId(peerScoreId);
                if (existing.isPresent()) {
                    throw new StateConflictException(); // duplicate final for this received score
                }
            }
        }

        // Scorer is the opponent (who assigned the score to this recipient)
        scorerAccountId = aggregate.participants().stream()
                .filter(p -> !p.accountId().equals(accountId))
                .map(BattleParticipant::accountId)
                .findFirst()
                .orElseThrow(StateConflictException::new);
        if (scorerParticipantId == null) {
            scorerParticipantId = aggregate.participants().stream()
                    .filter(p -> p.accountId().equals(scorerAccountId))
                    .map(BattleParticipant::id)
                    .findFirst()
                    .orElse(scorerAccountId);
        }

        try {
            aggregate.submitFairnessResponse(new SubmitFairnessResponse(
                    accountId,
                    command.battleId(),
                    command.clientCommandId(),
                    command.expectedSequence(),
                    now,
                    command.roundNumber(),
                    command.verdict()));
        } catch (IllegalStateException | IllegalArgumentException ex) {
            throw new StateConflictException();
        }

        FairnessResponse.Verdict domainVerdict = switch (command.verdict()) {
            case FAIR -> FairnessResponse.Verdict.FAIR;
            case UNFAIR -> FairnessResponse.Verdict.UNFAIR;
            case NO_RESPONSE -> FairnessResponse.Verdict.NO_RESPONSE;
        };

        UUID fairnessId = UUID.randomUUID();
        FairnessResponse recorded = FairnessResponse.submit(
                fairnessId,
                peerScoreId,
                recipient.id(),
                domainVerdict,
                command.clientCommandId(),
                now);
        fairnessResponses.record(recorded);

        boolean strikeCreated = false;
        UUID strikeAgainst = null;
        if (command.verdict() == FairnessVerdict.UNFAIR) {
            Strike strike = Strike.fromUnfairResponse(
                    UUID.randomUUID(),
                    command.battleId(),
                    roundRow != null ? roundRow.id() : UUID.randomUUID(),
                    peerScoreId,
                    recorded,
                    scorerParticipantId,
                    now);
            strikesByBattle
                    .computeIfAbsent(command.battleId(), k -> new ArrayList<>())
                    .add(strike);
            strikeCreated = true;
            strikeAgainst = scorerAccountId;
            if (!strike.concealedDuringLiveBattle() || strike.isActiveBattleProjection()) {
                throw new IllegalStateException("strike must remain concealed and non-projected");
            }
        }

        aggregates.save(aggregate);
        List<BattleEvent> events = aggregate.pullEvents();

        idempotency.putResult(
                accountId,
                command.clientCommandId(),
                fairnessId + (strikeCreated ? ":strike" : ":none"));

        return new SubmitFairnessResult(
                command.battleId(),
                command.roundNumber(),
                fairnessId,
                command.verdict(),
                strikeCreated,
                strikeAgainst,
                false,
                true,
                aggregate.currentRoundRuntime().map(BattleAggregate.RoundRuntime::roundState).orElse(rs),
                events);
    }

    /** Concealed strikes for a battle (result calculation only — not live projection). */
    public List<Strike> concealedStrikes(UUID battleId) {
        return List.copyOf(strikesByBattle.getOrDefault(battleId, List.of()));
    }
}
