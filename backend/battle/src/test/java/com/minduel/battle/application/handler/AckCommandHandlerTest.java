package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.AckCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class AckCommandHandlerTest {
    @Test
    void appliesValidAcknowledgement() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                AckCommandHandler.Outcome.APPLIED,
                handler((battle, participant) -> {}, aggregate, false).handle(command(), actor()));
        assertTrue(aggregate.invoked);
        assertEquals(4, aggregate.acknowledgedSequence);
    }

    @Test
    void duplicateDoesNotInvokeAggregate() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                AckCommandHandler.Outcome.DUPLICATE,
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

    private AckCommandHandler handler(
            AckCommandHandler.BattleMembershipPort membership, Aggregate aggregate, boolean duplicate) {
        return new AckCommandHandler(actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private AckCommand command() {
        return new AckCommand(
                "1.0",
                UUID.randomUUID(),
                AckCommand.Type.ACK,
                UUID.randomUUID(),
                5,
                OffsetDateTime.now(),
                new AckCommand.Payload(4));
    }

    private AckCommandHandler.WebSocketActor actor() {
        return new AckCommandHandler.WebSocketActor(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements AckCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements AckCommandHandler.BattleAggregatePort {
        @Override
        public AckCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(AckCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements AckCommandHandler.BattleAggregate {
        private boolean invoked;
        private boolean stale;
        private boolean wrongState;
        private long acknowledgedSequence;

        @Override
        public void requireExpectedSequence(long value) {
            if (stale) throw new IllegalStateException("stale sequence");
        }

        @Override
        public void requireAcknowledgementState(UUID participantId, long value) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        @Override
        public void acknowledge(UUID participantId, long value) {
            invoked = true;
            acknowledgedSequence = value;
        }
    }
}
