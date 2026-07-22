package com.minduel.profile.application;

import com.minduel.profile.application.port.BlockContextAuthorisationPort;
import com.minduel.profile.application.port.PairReservationInvalidationPort;
import com.minduel.profile.application.port.ProfileAuditPort;
import com.minduel.profile.application.port.ProfileIdempotencyPort;
import com.minduel.profile.domain.BlockEdge;
import com.minduel.profile.domain.BlockEdgeRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates authorised battle/report/history context, creates a directional block immediately, and
 * invalidates any pending reservation between the pair (KB BR-005).
 */
@Service
public class CreateBlockUseCase {
    public static final String OPERATION = "block.create";

    private final BlockEdgeRepository blocks;
    private final BlockContextAuthorisationPort contextAuthorisation;
    private final PairReservationInvalidationPort reservations;
    private final ProfileAuditPort audit;
    private final ProfileIdempotencyPort idempotency;
    private final Clock clock;

    public CreateBlockUseCase(
            BlockEdgeRepository blocks,
            BlockContextAuthorisationPort contextAuthorisation,
            PairReservationInvalidationPort reservations,
            ProfileAuditPort audit,
            ProfileIdempotencyPort idempotency,
            Clock clock) {
        this.blocks = Objects.requireNonNull(blocks, "blocks");
        this.contextAuthorisation = Objects.requireNonNull(contextAuthorisation, "contextAuthorisation");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public CreateBlockResult create(CreateBlockCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Block command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        if (actorContext.accountId().orElseThrow().equals(command.targetParticipantId())) {
            throw new IllegalArgumentException("A participant cannot block itself");
        }
        CreateBlockResult result = createFromAuthorisedContext(command, actorContext);
        if (result == null || result.blockId() == null || result.createdAt() == null || !result.active()) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public CreateBlockResult createFromAuthorisedContext(CreateBlockCommand command, ActorContext actorContext) {
        UUID actorId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        Optional<CreateBlockResult> replay =
                idempotency.find(actorId, OPERATION, command.idempotencyKey(), CreateBlockResult.class);
        if (replay.isPresent()) {
            return replay.get();
        }

        if (!contextAuthorisation.isAuthorised(actorId, command.contextType(), command.contextId())) {
            throw new ObjectForbiddenException();
        }
        if (blocks.existsActiveBetween(actorId, command.targetParticipantId())) {
            throw new StateConflictException();
        }

        Instant now = clock.instant();
        BlockEdge edge = BlockEdge.createActive(
                UUID.randomUUID(),
                actorId,
                command.targetParticipantId(),
                command.contextType().name(),
                command.contextId(),
                now);
        BlockEdge saved = blocks.create(edge);
        reservations.invalidatePendingBetween(actorId, command.targetParticipantId());

        audit.record(
                actorContext.correlationId(),
                actorId,
                "block.create",
                "block_edge",
                saved.id().toString(),
                Map.of(
                        "contextType", command.contextType().name(),
                        "target", command.targetParticipantId().toString()));

        CreateBlockResult result = new CreateBlockResult(
                saved.id(), OffsetDateTime.ofInstant(saved.createdAt(), ZoneOffset.UTC), saved.isActive());
        idempotency.store(actorId, OPERATION, command.idempotencyKey(), result);
        return result;
    }
}
