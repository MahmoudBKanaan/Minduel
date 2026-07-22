package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.AnswerCompletedCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class AnswerCompletedCommandHandlerTest {
    @Test
    void invokesAggregateForValidCommand() {
        Aggregate aggregate = new Aggregate();
        AnswerCompletedCommandHandler handler = handler((battle, participant) -> {}, aggregate, false);
        assertEquals(AnswerCompletedCommandHandler.Outcome.APPLIED, handler.handle(command(), actor()));
        assertTrue(aggregate.completed);
    }

    @Test
    void duplicateDoesNotInvokeAggregate() {
        Aggregate aggregate = new Aggregate();
        AnswerCompletedCommandHandler handler = handler((battle, participant) -> {}, aggregate, true);
        assertEquals(AnswerCompletedCommandHandler.Outcome.DUPLICATE, handler.handle(command(), actor()));
        assertFalse(aggregate.completed);
    }

    @Test
    void rejectsStaleSequence() {
        Aggregate aggregate = new Aggregate();
        aggregate.stale = true;
        assertThrows(
                IllegalStateException.class,
                () -> handler((battle, participant) -> {}, aggregate, false).handle(command(), actor()));
        assertFalse(aggregate.completed);
    }

    @Test
    void rejectsWrongParticipant() {
        Aggregate aggregate = new Aggregate();
        assertThrows(
                SecurityException.class,
                () -> handler(
                                (battle, participant) -> {
                                    throw new SecurityException("not a battle member");
                                },
                                aggregate,
                                false)
                        .handle(command(), actor()));
        assertFalse(aggregate.completed);
    }

    @Test
    void rejectsWrongState() {
        Aggregate aggregate = new Aggregate();
        aggregate.wrongState = true;
        assertThrows(
                IllegalStateException.class,
                () -> handler((battle, participant) -> {}, aggregate, false).handle(command(), actor()));
        assertFalse(aggregate.completed);
    }

    private AnswerCompletedCommandHandler handler(
            AnswerCompletedCommandHandler.BattleMembershipPort membership,
            Aggregate aggregate,
            boolean duplicate) {
        return new AnswerCompletedCommandHandler(
                actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private AnswerCompletedCommand command() {
        return new AnswerCompletedCommand(
                "1.0",
                UUID.randomUUID(),
                AnswerCompletedCommand.Type.ANSWER_COMPLETED,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new AnswerCompletedCommand.Payload(3, UUID.randomUUID()));
    }

    private AnswerCompletedCommandHandler.WebSocketActor actor() {
        return new AnswerCompletedCommandHandler.WebSocketActor(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate)
            implements AnswerCompletedCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(
                UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate)
            implements AnswerCompletedCommandHandler.BattleAggregatePort {
        @Override
        public AnswerCompletedCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(AnswerCompletedCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements AnswerCompletedCommandHandler.BattleAggregate {
        private boolean completed;
        private boolean stale;
        private boolean wrongState;

        @Override
        public void requireExpectedSequence(long expectedSequence) {
            if (stale) {
                throw new IllegalStateException("stale sequence");
            }
        }

        @Override
        public void requireAnswerCompletionState(
                UUID participantId, int roundNumber, UUID answerTurnId) {
            if (wrongState) {
                throw new IllegalStateException("wrong state");
            }
        }

        @Override
        public void answerCompleted(UUID participantId, int roundNumber, UUID answerTurnId) {
            completed = true;
        }
    }
}
