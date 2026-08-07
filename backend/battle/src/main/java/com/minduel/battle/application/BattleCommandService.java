package com.minduel.battle.application;

import com.minduel.battle.application.port.BattleCommandIdempotencyPort;
import com.minduel.battle.application.port.BattleCommandPersistencePort;
import com.minduel.battle.application.port.BattleCommandPersistencePort.CommitCommand;
import com.minduel.battle.application.port.BattleCommandPersistencePort.CommitResult;
import com.minduel.battle.application.port.BattleCommandPersistencePort.LoadedBattle;
import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand;
import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.CastCompetitionVote;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleCommand.Heartbeat;
import com.minduel.battle.domain.BattleCommand.LeaveBattle;
import com.minduel.battle.domain.BattleCommand.NextRoundReady;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleStateEvent;
import com.minduel.common.outbox.OutboxEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authoritative battle command application (KB D-017 / §23.3).
 *
 * <p>In one transaction: load aggregate with optimistic version, verify client-command idempotency,
 * apply the command, persist state + state events, and publish outbox events.
 */
@Service
public class BattleCommandService {
    public static final String AGGREGATE_TYPE = "battle";
    public static final int OUTBOX_SCHEMA_VERSION = 1;

    private final BattleCommandPersistencePort persistence;
    private final BattleCommandIdempotencyPort idempotency;

    public BattleCommandService(BattleCommandPersistencePort persistence, BattleCommandIdempotencyPort idempotency) {
        this.persistence = Objects.requireNonNull(persistence, "persistence");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
    }

    public enum Outcome {
        APPLIED,
        DUPLICATE,
        CONFLICT,
        NOT_FOUND,
        REJECTED
    }

    public record CommandResult(
            Outcome outcome,
            UUID battleId,
            UUID clientCommandId,
            long sequence,
            long version,
            List<BattleEvent> events,
            int outboxEnqueued,
            String detail) {
        public CommandResult {
            events = List.copyOf(Objects.requireNonNull(events, "events"));
        }
    }

    /**
     * Applies {@code command} under optimistic concurrency and transactional outbox enqueue.
     */
    @Transactional
    public CommandResult execute(BattleCommand command) {
        Objects.requireNonNull(command, "command");

        Optional<String> prior = idempotency.findResult(command.actorAccountId(), command.clientCommandId());
        if (prior.isPresent()) {
            AcceptedOutcome accepted = AcceptedOutcome.parse(prior.get());
            return new CommandResult(
                    Outcome.DUPLICATE,
                    command.battleId(),
                    command.clientCommandId(),
                    accepted.sequence(),
                    accepted.version(),
                    List.of(),
                    accepted.outboxEnqueued(),
                    "duplicate clientCommandId; returning accepted original outcome");
        }

        Optional<LoadedBattle> loaded = persistence.loadWithOptimisticLock(command.battleId());
        if (loaded.isEmpty()) {
            return new CommandResult(
                    Outcome.NOT_FOUND,
                    command.battleId(),
                    command.clientCommandId(),
                    -1,
                    -1,
                    List.of(),
                    0,
                    "battle not found");
        }

        LoadedBattle load = loaded.get();
        Battle before = load.snapshot();
        BattleAggregate aggregate = load.aggregate();

        try {
            apply(aggregate, command);
        } catch (IllegalStateException | IllegalArgumentException ex) {
            return new CommandResult(
                    Outcome.REJECTED,
                    command.battleId(),
                    command.clientCommandId(),
                    aggregate.sequence(),
                    aggregate.version(),
                    List.of(),
                    0,
                    ex.getMessage() == null ? "rejected" : ex.getMessage());
        }

        List<BattleEvent> domainEvents = aggregate.pullEvents();
        Battle after = aggregate.toBattleSnapshot();
        List<BattleStateEvent> stateEvents = toStateEvents(domainEvents);
        List<OutboxEvent> outbox = toOutboxEvents(domainEvents, command.receivedAt());

        CommitResult commit =
                persistence.commit(new CommitCommand(before, aggregate, domainEvents, stateEvents, outbox));
        if (!commit.applied()) {
            return new CommandResult(
                    Outcome.CONFLICT,
                    command.battleId(),
                    command.clientCommandId(),
                    before.sequence(),
                    before.version(),
                    List.of(),
                    0,
                    "optimistic version conflict");
        }

        String token = after.sequence() + ":" + after.version() + ":" + commit.outboxEnqueued();
        idempotency.putResult(command.actorAccountId(), command.clientCommandId(), token);

        return new CommandResult(
                Outcome.APPLIED,
                command.battleId(),
                command.clientCommandId(),
                after.sequence(),
                after.version(),
                domainEvents,
                commit.outboxEnqueued(),
                "applied");
    }

    private record AcceptedOutcome(long sequence, long version, int outboxEnqueued) {
        private static AcceptedOutcome parse(String token) {
            String[] parts = token.split(":", -1);
            if (parts.length != 3) {
                throw new IllegalStateException("invalid durable battle command result token");
            }
            try {
                return new AcceptedOutcome(
                        Long.parseLong(parts[0]), Long.parseLong(parts[1]), Integer.parseInt(parts[2]));
            } catch (NumberFormatException exception) {
                throw new IllegalStateException("invalid durable battle command result token", exception);
            }
        }
    }

    private static void apply(BattleAggregate aggregate, BattleCommand command) {
        switch (command) {
            case ConnectControl c -> aggregate.connectControl(c);
            case ConnectMedia c -> aggregate.connectMedia(c);
            case CastCompetitionVote c -> aggregate.castCompetitionVote(c);
            case AnswerStarted c -> aggregate.answerStarted(c);
            case AnswerCompleted c -> aggregate.answerCompleted(c);
            case SubmitPeerScore c -> aggregate.submitPeerScore(c);
            case SubmitFairnessResponse c -> aggregate.submitFairnessResponse(c);
            case DiscussionReady c -> aggregate.discussionReady(c);
            case NextRoundReady c -> aggregate.nextRoundReady(c);
            case LeaveBattle c -> aggregate.leaveBattle(c);
            case Heartbeat c -> aggregate.heartbeat(c);
        }
    }

    private static List<BattleStateEvent> toStateEvents(List<BattleEvent> domainEvents) {
        List<BattleStateEvent> rows = new ArrayList<>(domainEvents.size());
        for (BattleEvent e : domainEvents) {
            rows.add(new BattleStateEvent(
                    e.eventId(),
                    e.battleId(),
                    e.sequence(),
                    e.eventType(),
                    safePayloadJson(e),
                    e.occurredAt(),
                    e.correlationId()));
        }
        return rows;
    }

    private static List<OutboxEvent> toOutboxEvents(List<BattleEvent> domainEvents, Instant now) {
        List<OutboxEvent> out = new ArrayList<>(domainEvents.size());
        for (BattleEvent e : domainEvents) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventType", e.eventType());
            payload.put("sequence", e.sequence());
            payload.put("battleId", e.battleId().toString());
            payload.put("eventId", e.eventId().toString());
            payload.put("occurredAt", e.occurredAt().toString());
            out.add(OutboxEvent.create(
                    AGGREGATE_TYPE, e.battleId(), e.eventType(), OUTBOX_SCHEMA_VERSION, payload, now, now));
        }
        return out;
    }

    private static String safePayloadJson(BattleEvent e) {
        return "{\"eventType\":\""
                + e.eventType()
                + "\",\"sequence\":"
                + e.sequence()
                + ",\"battleId\":\""
                + e.battleId()
                + "\"}";
    }
}
