package com.minduel.battle.application.handler;

import com.minduel.battle.api.ws.command.LeaveBattleCommand;
import java.util.UUID;
import java.util.function.Supplier;

public final class LeaveBattleCommandHandler {
    private final ParticipantAuthenticationPort authentication;
    private final BattleMembershipPort membership;
    private final CommandIdempotencyPort idempotency;
    private final BattleAggregatePort battles;

    public LeaveBattleCommandHandler(
            ParticipantAuthenticationPort authentication,
            BattleMembershipPort membership,
            CommandIdempotencyPort idempotency,
            BattleAggregatePort battles) {
        this.authentication = authentication;
        this.membership = membership;
        this.idempotency = idempotency;
        this.battles = battles;
    }

    public Outcome handle(LeaveBattleCommand command, WebSocketActor actor) {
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
                    aggregate.requireLeaveBattleState(actor.participantId());
                    aggregate.leaveBattle(
                            actor.participantId(),
                            command.payload().reason(),
                            command.payload().reportIntent());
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

        void requireLeaveBattleState(UUID participantId);

        void leaveBattle(UUID participantId, LeaveBattleCommand.Reason reason, boolean reportIntent);
    }
}
