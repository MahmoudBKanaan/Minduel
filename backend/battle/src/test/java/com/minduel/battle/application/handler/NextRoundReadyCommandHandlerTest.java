package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.NextRoundReadyCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class NextRoundReadyCommandHandlerTest {
    @Test
    void appliesValidReadiness() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                NextRoundReadyCommandHandler.Outcome.APPLIED,
                handler((battle, participant) -> {}, aggregate, false).handle(command(), actor()));
        assertTrue(aggregate.ready);
    }

    @Test
    void duplicateDoesNotInvokeAggregate() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                NextRoundReadyCommandHandler.Outcome.DUPLICATE,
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

    private NextRoundReadyCommandHandler handler(
            NextRoundReadyCommandHandler.BattleMembershipPort membership, Aggregate aggregate, boolean duplicate) {
        return new NextRoundReadyCommandHandler(actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private NextRoundReadyCommand command() {
        return new NextRoundReadyCommand(
                "1.0",
                UUID.randomUUID(),
                NextRoundReadyCommand.Type.NEXT_ROUND_READY,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new NextRoundReadyCommand.Payload(3, true));
    }

    private NextRoundReadyCommandHandler.WebSocketActor actor() {
        return new NextRoundReadyCommandHandler.WebSocketActor(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements NextRoundReadyCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements NextRoundReadyCommandHandler.BattleAggregatePort {
        @Override
        public NextRoundReadyCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(NextRoundReadyCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements NextRoundReadyCommandHandler.BattleAggregate {
        private boolean invoked;
        private boolean stale;
        private boolean wrongState;
        private boolean ready;

        @Override
        public void requireExpectedSequence(long value) {
            if (stale) throw new IllegalStateException("stale sequence");
        }

        @Override
        public void requireNextRoundReadyState(UUID participantId, int roundNumber) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        @Override
        public void setNextRoundReady(UUID participantId, int roundNumber, boolean value) {
            invoked = true;
            ready = value;
        }
    }
}
