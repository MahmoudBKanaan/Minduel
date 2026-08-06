package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.AnswerStartedCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class AnswerStartedCommandHandlerTest {
    @Test
    void invokesOwnedTurnOnce() {
        Aggregate aggregate = new Aggregate();
        AnswerStartedCommandHandler handler = new AnswerStartedCommandHandler(
                actor -> {}, (battle, participant) -> {}, new Once(false), new Port(aggregate));
        assertEquals(AnswerStartedCommandHandler.Outcome.APPLIED, handler.handle(command(), actor()));
        assertTrue(aggregate.started);
    }

    @Test
    void duplicateDoesNotStartAgain() {
        Aggregate aggregate = new Aggregate();
        AnswerStartedCommandHandler handler = new AnswerStartedCommandHandler(
                actor -> {}, (battle, participant) -> {}, new Once(true), new Port(aggregate));
        assertEquals(AnswerStartedCommandHandler.Outcome.DUPLICATE, handler.handle(command(), actor()));
        assertFalse(aggregate.started);
    }

    @Test
    void staleSequence() {
        Aggregate aggregate = new Aggregate();
        aggregate.stale = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate)
                .handle(command(), actor()));
        assertFalse(aggregate.started);
    }

    @Test
    void wrongParticipant() {
        Aggregate aggregate = new Aggregate();
        assertThrows(SecurityException.class, () -> handler(
                        (battle, participant) -> {
                            throw new SecurityException("not member");
                        },
                        aggregate)
                .handle(command(), actor()));
        assertFalse(aggregate.started);
    }

    @Test
    void wrongState() {
        Aggregate aggregate = new Aggregate();
        aggregate.wrongState = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate)
                .handle(command(), actor()));
        assertFalse(aggregate.started);
    }

    private AnswerStartedCommandHandler handler(
            AnswerStartedCommandHandler.BattleMembershipPort membership, Aggregate aggregate) {
        return new AnswerStartedCommandHandler(actor -> {}, membership, new Once(false), new Port(aggregate));
    }

    private AnswerStartedCommand command() {
        return new AnswerStartedCommand(
                "1.0",
                UUID.randomUUID(),
                AnswerStartedCommand.Type.ANSWER_STARTED,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new AnswerStartedCommand.Payload(3, UUID.randomUUID()));
    }

    private AnswerStartedCommandHandler.WebSocketActor actor() {
        return new AnswerStartedCommandHandler.WebSocketActor(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements AnswerStartedCommandHandler.CommandIdempotencyPort {
        public <T> T executeOnce(UUID participant, UUID command, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements AnswerStartedCommandHandler.BattleAggregatePort {
        public AnswerStartedCommandHandler.BattleAggregate loadForUpdate(UUID battle) {
            return aggregate;
        }

        public void save(AnswerStartedCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements AnswerStartedCommandHandler.BattleAggregate {
        boolean started;
        boolean stale;
        boolean wrongState;

        public void requireExpectedSequence(long sequence) {
            if (stale) throw new IllegalStateException("stale");
        }

        public void requireAnswerStartState(UUID participant, int round, UUID turn) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        public void answerStarted(UUID participant, int round, UUID turn) {
            started = true;
        }
    }
}
