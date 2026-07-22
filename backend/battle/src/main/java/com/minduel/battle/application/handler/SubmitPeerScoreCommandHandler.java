package com.minduel.battle.application.handler;

import com.minduel.battle.api.ws.command.SubmitPeerScoreCommand;
import java.util.UUID;
import java.util.function.Supplier;

public final class SubmitPeerScoreCommandHandler {
    private final ParticipantAuthenticationPort authentication;
    private final BattleMembershipPort membership;
    private final CommandIdempotencyPort idempotency;
    private final BattleAggregatePort battles;

    public SubmitPeerScoreCommandHandler(
            ParticipantAuthenticationPort authentication,
            BattleMembershipPort membership,
            CommandIdempotencyPort idempotency,
            BattleAggregatePort battles) {
        this.authentication = authentication;
        this.membership = membership;
        this.idempotency = idempotency;
        this.battles = battles;
    }

    public Outcome handle(SubmitPeerScoreCommand command, WebSocketActor actor) {
        if (command == null || actor == null) {
            throw new IllegalArgumentException("Command and actor required");
        }
        authentication.requireAuthenticatedParticipant(actor);
        membership.requireBattleMember(command.battleId(), actor.participantId());
        return idempotency.executeOnce(
                actor.participantId(),
                command.clientCommandId(),
                () -> {
                    BattleAggregate aggregate = battles.loadForUpdate(command.battleId());
                    aggregate.requireExpectedSequence(command.expectedSequence());
                    aggregate.requirePeerScoreState(
                            actor.participantId(),
                            command.payload().roundNumber(),
                            command.payload().answerTurnId());
                    aggregate.submitPeerScore(
                            actor.participantId(),
                            command.payload().roundNumber(),
                            command.payload().answerTurnId(),
                            command.payload().score());
                    battles.save(aggregate);
                    return Outcome.APPLIED;
                },
                Outcome.DUPLICATE);
    }

    public enum Outcome {
        APPLIED,
        DUPLICATE
    }

    public record WebSocketActor(UUID accountId, UUID participantId, UUID sessionId) {
        public WebSocketActor {
            if (accountId == null || participantId == null || sessionId == null) {
                throw new IllegalArgumentException("Authenticated actor identifiers required");
            }
        }
    }

    public interface ParticipantAuthenticationPort {
        void requireAuthenticatedParticipant(WebSocketActor actor);
    }

    public interface BattleMembershipPort {
        void requireBattleMember(UUID battleId, UUID participantId);
    }

    public interface CommandIdempotencyPort {
        <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult);
    }

    public interface BattleAggregatePort {
        BattleAggregate loadForUpdate(UUID battleId);

        void save(BattleAggregate aggregate);
    }

    public interface BattleAggregate {
        void requireExpectedSequence(long expectedSequence);

        void requirePeerScoreState(UUID scorerParticipantId, int roundNumber, UUID answerTurnId);

        void submitPeerScore(UUID scorerParticipantId, int roundNumber, UUID answerTurnId, int score);
    }
}
