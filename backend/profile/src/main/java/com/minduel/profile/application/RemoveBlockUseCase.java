package com.minduel.profile.application;

import com.minduel.profile.application.port.ProfileAuditPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.domain.BlockEdge;
import com.minduel.profile.domain.BlockEdgeRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Requires ownership of the block edge, treats removal as explicit confirmation (idempotent key),
 * and writes audit without disclosing other participants' block rows (KB safety).
 */
@Service
public class RemoveBlockUseCase {
    public static final String OPERATION = "block.remove";

    private final BlockEdgeRepository blocks;
    private final ProfileAuditPort audit;
    private final ProfileIdempotencyPort idempotency;
    private final Clock clock;

    public RemoveBlockUseCase(
            BlockEdgeRepository blocks,
            ProfileAuditPort audit,
            ProfileIdempotencyPort idempotency,
            Clock clock) {
        this.blocks = Objects.requireNonNull(blocks, "blocks");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public DeleteBlockResult remove(DeleteBlockCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Delete-block command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        DeleteBlockResult result = removeOwned(command, actorContext);
        if (result == null) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public DeleteBlockResult removeOwned(DeleteBlockCommand command, ActorContext actorContext) {
        UUID actorId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        Optional<DeleteBlockResult> replay =
                idempotency.find(actorId, OPERATION, command.idempotencyKey(), DeleteBlockResult.class);
        if (replay.isPresent()) {
            return replay.get();
        }

        // Explicit confirmation is the idempotency key + DELETE method (API contract).
        Instant now = clock.instant();
        Optional<BlockEdge> found = blocks.findById(command.blockId());
        if (found.isEmpty()) {
            // Non-disclosing: treat as already removed / not owned.
            DeleteBlockResult notFound = new DeleteBlockResult(false);
            idempotency.store(actorId, OPERATION, command.idempotencyKey(), notFound);
            return notFound;
        }
        BlockEdge edge = found.get();
        if (!edge.blockerAccountId().equals(actorId)) {
            // Do not reveal existence of another participant's block.
            DeleteBlockResult foreign = new DeleteBlockResult(false);
            idempotency.store(actorId, OPERATION, command.idempotencyKey(), foreign);
            return foreign;
        }
        if (!edge.isActive()) {
            DeleteBlockResult already = new DeleteBlockResult(false);
            idempotency.store(actorId, OPERATION, command.idempotencyKey(), already);
            return already;
        }

        boolean removed = blocks.removeOwnedActive(edge.id(), actorId, now);
        if (removed) {
            audit.record(
                    actorContext.correlationId(),
                    actorId,
                    "block.remove",
                    "block_edge",
                    edge.id().toString(),
                    Map.of("explicitConfirmation", "true"));
        }
        DeleteBlockResult result = new DeleteBlockResult(removed);
        idempotency.store(actorId, OPERATION, command.idempotencyKey(), result);
        return result;
    }
}
