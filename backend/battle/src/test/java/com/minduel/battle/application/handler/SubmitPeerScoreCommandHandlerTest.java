package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.SubmitPeerScoreCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class SubmitPeerScoreCommandHandlerTest {
    @Test
    void submitsValidPeerScore() {
        Aggregate aggregate = new Aggregate();
        SubmitPeerScoreCommandHandler handler = handler((battle, participant) -> {}, aggregate, false);
        assertEquals(SubmitPeerScoreCommandHandler.Outcome.APPLIED, handler.handle(command(), actor()));
        assertTrue(aggregate.submitted);
        assertEquals(8, aggregate.score);
    }

    @Test
    void duplicateDoesNotSubmitAgain() {
        Aggregate aggregate = new Aggregate();
        SubmitPeerScoreCommandHandler handler = handler((battle, participant) -> {}, aggregate, true);
        assertEquals(SubmitPeerScoreCommandHandler.Outcome.DUPLICATE, handler.handle(command(), actor()));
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

    private SubmitPeerScoreCommandHandler handler(
            SubmitPeerScoreCommandHandler.BattleMembershipPort membership, Aggregate aggregate, boolean duplicate) {
        return new SubmitPeerScoreCommandHandler(actor -> {}, membership, new Once(duplicate), new Port(aggregate));
    }

    private SubmitPeerScoreCommand command() {
        return new SubmitPeerScoreCommand(
                "1.0",
                UUID.randomUUID(),
                SubmitPeerScoreCommand.Type.SUBMIT_PEER_SCORE,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new SubmitPeerScoreCommand.Payload(3, UUID.randomUUID(), 8));
    }

    private SubmitPeerScoreCommandHandler.WebSocketActor actor() {
        return new SubmitPeerScoreCommandHandler.WebSocketActor(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements SubmitPeerScoreCommandHandler.CommandIdempotencyPort {
        @Override
        public <T> T executeOnce(UUID participantId, UUID commandId, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements SubmitPeerScoreCommandHandler.BattleAggregatePort {
        @Override
        public SubmitPeerScoreCommandHandler.BattleAggregate loadForUpdate(UUID battleId) {
            return aggregate;
        }

        @Override
        public void save(SubmitPeerScoreCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements SubmitPeerScoreCommandHandler.BattleAggregate {
        private boolean submitted;
        private boolean stale;
        private boolean wrongState;
        private int score;

        @Override
        public void requireExpectedSequence(long expectedSequence) {
            if (stale) throw new IllegalStateException("stale sequence");
        }

        @Override
        public void requirePeerScoreState(UUID participantId, int roundNumber, UUID answerTurnId) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        @Override
        public void submitPeerScore(UUID participantId, int roundNumber, UUID answerTurnId, int value) {
            submitted = true;
            score = value;
        }
    }
}
