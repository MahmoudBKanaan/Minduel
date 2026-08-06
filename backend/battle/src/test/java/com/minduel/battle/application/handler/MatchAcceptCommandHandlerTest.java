package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.MatchAcceptCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class MatchAcceptCommandHandlerTest {
    @Test
    void authenticatesChecksMembershipAndInvokesAggregateOnce() {
        AtomicBoolean authenticated = new AtomicBoolean();
        AtomicBoolean member = new AtomicBoolean();
        Aggregate aggregate = new Aggregate();
        MatchAcceptCommandHandler handler = new MatchAcceptCommandHandler(
                actor -> authenticated.set(true),
                (battleId, participantId) -> member.set(true),
                new Once(false),
                new Port(aggregate));
        assertEquals(MatchAcceptCommandHandler.Outcome.APPLIED, handler.handle(command(), actor()));
        assertTrue(authenticated.get() && member.get() && aggregate.responded);
    }

    @Test
    void duplicateDoesNotInvokeAggregate() {
        Aggregate aggregate = new Aggregate();
        MatchAcceptCommandHandler handler = new MatchAcceptCommandHandler(
                actor -> {}, (battleId, participantId) -> {}, new Once(true), new Port(aggregate));
        assertEquals(MatchAcceptCommandHandler.Outcome.DUPLICATE, handler.handle(command(), actor()));
        assertFalse(aggregate.responded);
    }

    @Test
    void staleSequenceIsRejected() {
        Aggregate aggregate = new Aggregate();
        aggregate.stale = true;
        MatchAcceptCommandHandler handler = handler((battleId, participantId) -> {}, aggregate);
        assertThrows(IllegalStateException.class, () -> handler.handle(command(), actor()));
        assertFalse(aggregate.responded);
    }

    @Test
    void wrongParticipantIsRejectedBeforeAggregate() {
        Aggregate aggregate = new Aggregate();
        MatchAcceptCommandHandler handler = handler(
                (battleId, participantId) -> {
                    throw new SecurityException("not a member");
                },
                aggregate);
        assertThrows(SecurityException.class, () -> handler.handle(command(), actor()));
        assertFalse(aggregate.responded);
    }

    @Test
    void wrongStateIsRejected() {
        Aggregate aggregate = new Aggregate();
        aggregate.wrongState = true;
        MatchAcceptCommandHandler handler = handler((battleId, participantId) -> {}, aggregate);
        assertThrows(IllegalStateException.class, () -> handler.handle(command(), actor()));
        assertFalse(aggregate.responded);
    }

    private MatchAcceptCommandHandler handler(
            MatchAcceptCommandHandler.BattleMembershipPort membership, Aggregate aggregate) {
        return new MatchAcceptCommandHandler(actor -> {}, membership, new Once(false), new Port(aggregate));
    }

    private MatchAcceptCommand command() {
        return new MatchAcceptCommand(
                "1.0",
                UUID.randomUUID(),
                MatchAcceptCommand.Type.MATCH_ACCEPT,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new MatchAcceptCommand.Payload(MatchAcceptCommand.Decision.ACCEPT, UUID.randomUUID(), 1));
    }

    private MatchAcceptCommandHandler.WebSocketActor actor() {
        return new MatchAcceptCommandHandler.WebSocketActor(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements MatchAcceptCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID clientCommandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements MatchAcceptCommandHandler.BattleAggregatePort {
        @Override
        public MatchAcceptCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(MatchAcceptCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements MatchAcceptCommandHandler.BattleAggregate {
        private boolean responded;
        private boolean stale;
        private boolean wrongState;

        public void requireMatch(UUID matchId) {}

        public void requireExpectedSequence(long expectedSequence) {
            if (stale) throw new IllegalStateException("stale");
        }

        public void requireMatchResponseState(long expectedLeaseVersion) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        public void respond(UUID participantId, MatchAcceptCommand.Decision decision) {
            responded = true;
        }
    }
}
