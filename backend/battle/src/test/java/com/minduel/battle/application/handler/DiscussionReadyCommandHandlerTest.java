package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.DiscussionReadyCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class DiscussionReadyCommandHandlerTest {
    @Test
    void appliesValidReadiness() {
        Aggregate aggregate = new Aggregate();
        DiscussionReadyCommandHandler handler = handler((battle, participant) -> {}, aggregate, false);
        assertEquals(DiscussionReadyCommandHandler.Outcome.APPLIED, handler.handle(command(), actor()));
        assertTrue(aggregate.invoked);
        assertTrue(aggregate.ready);
        assertFalse(aggregate.extension);
    }

    @Test
    void duplicateDoesNotInvokeAggregate() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                DiscussionReadyCommandHandler.Outcome.DUPLICATE,
                handler((battle, participant) -> {}, aggregate, true).handle(command(), actor()));
        assertFalse(aggregate.invoked);
    }

    @Test
    void rejectsStaleSequence() {
        Aggregate aggregate = new Aggregate();
        aggregate.stale = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate, false)
                .handle(command(), actor()));
        assertFalse(aggregate.invoked);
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
        assertFalse(aggregate.invoked);
    }

    @Test
    void rejectsWrongState() {
        Aggregate aggregate = new Aggregate();
        aggregate.wrongState = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate, false)
                .handle(command(), actor()));
        assertFalse(aggregate.invoked);
    }

    private DiscussionReadyCommandHandler handler(
            DiscussionReadyCommandHandler.BattleMembershipPort membership, Aggregate aggregate, boolean duplicate) {
        return new DiscussionReadyCommandHandler(actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private DiscussionReadyCommand command() {
        return new DiscussionReadyCommand(
                "1.0",
                UUID.randomUUID(),
                DiscussionReadyCommand.Type.DISCUSSION_READY,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new DiscussionReadyCommand.Payload(3, true, false));
    }

    private DiscussionReadyCommandHandler.WebSocketActor actor() {
        return new DiscussionReadyCommandHandler.WebSocketActor(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements DiscussionReadyCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements DiscussionReadyCommandHandler.BattleAggregatePort {
        @Override
        public DiscussionReadyCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(DiscussionReadyCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements DiscussionReadyCommandHandler.BattleAggregate {
        private boolean invoked;
        private boolean stale;
        private boolean wrongState;
        private boolean ready;
        private boolean extension;

        @Override
        public void requireExpectedSequence(long expectedSequence) {
            if (stale) throw new IllegalStateException("stale sequence");
        }

        @Override
        public void requireDiscussionReadyState(UUID participantId, int roundNumber) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        @Override
        public void setDiscussionReady(
                UUID participantId, int roundNumber, boolean readyValue, boolean extensionValue) {
            invoked = true;
            ready = readyValue;
            extension = extensionValue;
        }
    }
}
