package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.port.CancelIdempotencyPort;
import com.minduel.matchmaking.application.port.ChurnCooldownPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.QueueMembershipPort;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Cancels the actor's current queue membership (KB BR-001 / queue churn policy).
 *
 * <p>Removes membership idempotently, clears live context when it was QUEUE, and applies join/cancel
 * churn cooldown without disclosing internal thresholds.
 */
@Service
public class CancelQueueUseCase {
    private final QueueMembershipPort memberships;
    private final LiveContextPort liveContexts;
    private final ChurnCooldownPort churnCooldowns;
    private final CancelIdempotencyPort idempotency;
    private final Clock clock;

    public CancelQueueUseCase(
            QueueMembershipPort memberships,
            LiveContextPort liveContexts,
            ChurnCooldownPort churnCooldowns,
            CancelIdempotencyPort idempotency,
            Clock clock) {
        this.memberships = Objects.requireNonNull(memberships, "memberships");
        this.liveContexts = Objects.requireNonNull(liveContexts, "liveContexts");
        this.churnCooldowns = Objects.requireNonNull(churnCooldowns, "churnCooldowns");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public CancelQueueResult cancel(CancelQueueCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Context required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        CancelQueueResult result = cancelOwnedCurrentMembership(command, actor);
        if (result == null) {
            throw new StateConflictException();
        }
        return result;
    }

    public CancelQueueResult cancelOwnedCurrentMembership(
            CancelQueueCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID accountId = actor.accountId().orElseThrow(AuthenticationFailureException::new);

        Optional<CancelQueueResult> replay =
                idempotency.find(accountId, command.idempotencyKey());
        if (replay.isPresent()) {
            return replay.get();
        }

        Instant now = clock.instant();
        Optional<QueueMembership> removed = memberships.removeByAccount(accountId);

        // Always clear queue live context for this account (idempotent if already empty).
        liveContexts.clearIfQueue(accountId);

        boolean cancelled = removed.isPresent();
        Instant cooldownEnd = churnCooldowns.applyCancelCooldown(accountId, now);
        OffsetDateTime cooldownUntil =
                cooldownEnd == null ? null : OffsetDateTime.ofInstant(cooldownEnd, ZoneOffset.UTC);

        CancelQueueResult result = new CancelQueueResult(cancelled, cooldownUntil);
        idempotency.save(accountId, command.idempotencyKey(), result);
        return result;
    }
}
