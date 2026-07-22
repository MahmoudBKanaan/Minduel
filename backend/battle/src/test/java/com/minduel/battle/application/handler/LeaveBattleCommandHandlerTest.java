package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.LeaveBattleCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class LeaveBattleCommandHandlerTest {
    @Test
    void appliesValidLeave() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                LeaveBattleCommandHandler.Outcome.APPLIED,
                handler((battle, participant) -> {}, aggregate, false).handle(command(), actor()));
        assertTrue(aggregate.left);
        assertEquals(LeaveBattleCommand.Reason.SAFETY, aggregate.reason);
        assertTrue(aggregate.reportIntent);
    }

    @Test
    void duplicateDoesNotInvokeAggregate() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                LeaveBattleCommandHandler.Outcome.DUPLICATE,
                handler((battle, participant) -> {}, aggregate, true).handle(command(), actor()));
        assertFalse(aggregate.left);
    }

    @Test
    void rejectsStaleSequence() {
        Aggregate aggregate = new Aggregate();
        aggregate.stale = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate, false)
                .handle(command(), actor()));
    }

    @Test
    void rejectsWrongParticipant() {
        Aggregate aggregate = new Aggregate();
        assertThrows(SecurityException.class, () -> handler(
                        (battle, participant) -> {
                            throw new SecurityException("not member");
                        },
                        aggregate,
                        false)
                .handle(command(), actor()));
    }

    @Test
    void rejectsWrongState() {
        Aggregate aggregate = new Aggregate();
        aggregate.wrongState = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate, false)
                .handle(command(), actor()));
    }

    private LeaveBattleCommandHandler handler(
            LeaveBattleCommandHandler.BattleMembershipPort membership, Aggregate aggregate, boolean duplicate) {
        return new LeaveBattleCommandHandler(actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private LeaveBattleCommand command() {
        return new LeaveBattleCommand(
                "1.0",
                UUID.randomUUID(),
                LeaveBattleCommand.Type.LEAVE_BATTLE,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new LeaveBattleCommand.Payload(LeaveBattleCommand.Reason.SAFETY, true));
    }

    private LeaveBattleCommandHandler.WebSocketActor actor() {
        return new LeaveBattleCommandHandler.WebSocketActor(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements LeaveBattleCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements LeaveBattleCommandHandler.BattleAggregatePort {
        @Override
        public LeaveBattleCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(LeaveBattleCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements LeaveBattleCommandHandler.BattleAggregate {
        private boolean left;
        private boolean stale;
        private boolean wrongState;
        private boolean reportIntent;
        private LeaveBattleCommand.Reason reason;

        @Override
        public void requireExpectedSequence(long value) {
            if (stale) throw new IllegalStateException("stale sequence");
        }

        @Override
        public void requireLeaveBattleState(UUID participantId) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        @Override
        public void leaveBattle(UUID participantId, LeaveBattleCommand.Reason value, boolean report) {
            left = true;
            reason = value;
            reportIntent = report;
        }
    }
}
