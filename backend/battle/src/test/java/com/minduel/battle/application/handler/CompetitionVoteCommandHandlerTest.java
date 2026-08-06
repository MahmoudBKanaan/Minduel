package com.minduel.battle.application.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.api.ws.command.CompetitionVoteCommand;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

final class CompetitionVoteCommandHandlerTest {
    @Test
    void invokesOwnedAggregateOnce() {
        Aggregate aggregate = new Aggregate();
        CompetitionVoteCommandHandler handler = new CompetitionVoteCommandHandler(
                actor -> {}, (battle, participant) -> {}, new Once(false), new Port(aggregate));
        assertEquals(CompetitionVoteCommandHandler.Outcome.APPLIED, handler.handle(command(), actor()));
        assertTrue(aggregate.voted);
    }

    @Test
    void duplicateDoesNotVote() {
        Aggregate aggregate = new Aggregate();
        CompetitionVoteCommandHandler handler = new CompetitionVoteCommandHandler(
                actor -> {}, (battle, participant) -> {}, new Once(true), new Port(aggregate));
        assertEquals(CompetitionVoteCommandHandler.Outcome.DUPLICATE, handler.handle(command(), actor()));
        assertFalse(aggregate.voted);
    }

    @Test
    void staleSequence() {
        Aggregate aggregate = new Aggregate();
        aggregate.stale = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate)
                .handle(command(), actor()));
        assertFalse(aggregate.voted);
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
        assertFalse(aggregate.voted);
    }

    @Test
    void wrongState() {
        Aggregate aggregate = new Aggregate();
        aggregate.wrongState = true;
        assertThrows(IllegalStateException.class, () -> handler((battle, participant) -> {}, aggregate)
                .handle(command(), actor()));
        assertFalse(aggregate.voted);
    }

    private CompetitionVoteCommandHandler handler(
            CompetitionVoteCommandHandler.BattleMembershipPort membership, Aggregate aggregate) {
        return new CompetitionVoteCommandHandler(actor -> {}, membership, new Once(false), new Port(aggregate));
    }

    private CompetitionVoteCommand command() {
        return new CompetitionVoteCommand(
                "1.0",
                UUID.randomUUID(),
                CompetitionVoteCommand.Type.COMPETITION_VOTE,
                UUID.randomUUID(),
                2,
                OffsetDateTime.now(),
                new CompetitionVoteCommand.Payload(UUID.randomUUID(), 1));
    }

    private CompetitionVoteCommandHandler.WebSocketActor actor() {
        return new CompetitionVoteCommandHandler.WebSocketActor(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    }

    private record Once(boolean duplicate) implements CompetitionVoteCommandHandler.CommandIdempotencyPort {
        public <T> T executeOnce(UUID participant, UUID command, Supplier<T> operation, T duplicateResult) {
            return duplicate ? duplicateResult : operation.get();
        }
    }

    private record Port(Aggregate aggregate) implements CompetitionVoteCommandHandler.BattleAggregatePort {
        public CompetitionVoteCommandHandler.BattleAggregate loadForUpdate(UUID battle) {
            return aggregate;
        }

        public void save(CompetitionVoteCommandHandler.BattleAggregate value) {}
    }

    private static final class Aggregate implements CompetitionVoteCommandHandler.BattleAggregate {
        boolean voted;
        boolean stale;
        boolean wrongState;

        public void requireExpectedSequence(long sequence) {
            if (stale) throw new IllegalStateException("stale");
        }

        public void requireCompetitionVoteState(long version) {
            if (wrongState) throw new IllegalStateException("wrong state");
        }

        public void vote(UUID participant, UUID competition) {
            voted = true;
        }
    }
}
