package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.SubmitFairnessResponseCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class SubmitFairnessResponseCommandHandlerTest {
    @Test
    void submitsValidResponse() {
        Aggregate aggregate = new Aggregate();
        SubmitFairnessResponseCommandHandler handler = handler((battle, participant) -> {}, aggregate, false);
        assertEquals(SubmitFairnessResponseCommandHandler.Outcome.APPLIED, handler.handle(command(), actor()));
        assertTrue(aggregate.submitted);
        assertEquals(SubmitFairnessResponseCommand.Response.UNFAIR, aggregate.response);
    }

    @Test
    void duplicateDoesNotSubmitAgain() {
        Aggregate aggregate = new Aggregate();
        assertEquals(
                SubmitFairnessResponseCommandHandler.Outcome.DUPLICATE,
                handler((battle, participant) -> {}, aggregate, true).handle(command(), actor()));
        assertFalse(aggregate.submitted);
    }

    @Test
    void rejectsStaleSequence() {
        Aggregate aggregate = new Aggregate();
        aggregate.stale = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate, false)
                .handle(command(), actor()));
        assertFalse(aggregate.submitted);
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
        assertFalse(aggregate.submitted);
    }

    @Test
    void rejectsWrongState() {
        Aggregate aggregate = new Aggregate();
        aggregate.wrongState = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate, false)
                .handle(command(), actor()));
        assertFalse(aggregate.submitted);
    }

    private SubmitFairnessResponseCommandHandler handler(
            SubmitFairnessResponseCommandHandler.BattleMembershipPort membership,
            Aggregate aggregate,
            boolean duplicate) {
        return new SubmitFairnessResponseCommandHandler(
                actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private SubmitFairnessResponseCommand command() {
        return new SubmitFairnessResponseCommand(
                "1.0",
                UUID.randomUUID(),
                SubmitFairnessResponseCommand.Type.SUBMIT_FAIRNESS_RESPONSE,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new SubmitFairnessResponseCommand.Payload(
                        3, UUID.randomUUID(), SubmitFairnessResponseCommand.Response.UNFAIR));
    }

    private SubmitFairnessResponseCommandHandler.WebSocketActor actor() {
        return new SubmitFairnessResponseCommandHandler.WebSocketActor(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements SubmitFairnessResponseCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements SubmitFairnessResponseCommandHandler.BattleAggregatePort {
        @Override
        public SubmitFairnessResponseCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(SubmitFairnessResponseCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements SubmitFairnessResponseCommandHandler.BattleAggregate {
        private boolean submitted;
        private boolean stale;
        private boolean wrongState;
        private SubmitFairnessResponseCommand.Response response;

        @Override
        public void requireExpectedSequence(long expectedSequence) {
            if (stale) throw new IllegalStateException("stale sequence");
        }

        @Override
        public void requireFairnessResponseState(UUID participantId, int roundNumber, UUID receivedScoreId) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        @Override
        public void submitFairnessResponse(
                UUID participantId,
                int roundNumber,
                UUID receivedScoreId,
                SubmitFairnessResponseCommand.Response value) {
            submitted = true;
            response = value;
        }
    }
}
