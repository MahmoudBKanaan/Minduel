package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.HeartbeatCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class HeartbeatCommandHandlerTest {
    @Test
    void appliesValidHeartbeat() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                HeartbeatCommandHandler.Outcome.APPLIED,
                handler((battle, participant) -> {}, aggregate, false).handle(command(), actor()));
        assertTrue(aggregate.invoked);
        assertEquals(4, aggregate.lastReceivedSequence);
    }

    @Test
    void duplicateDoesNotInvokeAggregate() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                HeartbeatCommandHandler.Outcome.DUPLICATE,
                handler((battle, participant) -> {}, aggregate, true).handle(command(), actor()));
        assertFalse(aggregate.invoked);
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

    private HeartbeatCommandHandler handler(
            HeartbeatCommandHandler.BattleMembershipPort membership, Aggregate aggregate, boolean duplicate) {
        return new HeartbeatCommandHandler(actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private HeartbeatCommand command() {
        return new HeartbeatCommand(
                "1.0",
                UUID.randomUUID(),
                HeartbeatCommand.Type.HEARTBEAT,
                UUID.randomUUID(),
                5,
                OffsetDateTime.now(),
                new HeartbeatCommand.Payload(4, HeartbeatCommand.ClientState.RECONNECTING));
    }

    private HeartbeatCommandHandler.WebSocketActor actor() {
        return new HeartbeatCommandHandler.WebSocketActor(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements HeartbeatCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements HeartbeatCommandHandler.BattleAggregatePort {
        @Override
        public HeartbeatCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(HeartbeatCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements HeartbeatCommandHandler.BattleAggregate {
        private boolean invoked;
        private boolean stale;
        private boolean wrongState;
        private long lastReceivedSequence;

        @Override
        public void requireExpectedSequence(long value) {
            if (stale) throw new IllegalStateException("stale sequence");
        }

        @Override
        public void requireHeartbeatState(UUID participantId) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        @Override
        public void heartbeat(UUID participantId, long value, HeartbeatCommand.ClientState clientState) {
            invoked = true;
            lastReceivedSequence = value;
        }
    }
}
