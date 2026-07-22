package com.minduel.safety.application;

import com.minduel.safety.domain.Appeal;
import com.minduel.safety.domain.AppealRepository;
import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationActionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Submits an appeal against an eligible moderation action (KB §15).
 *
 * <p>Validates eligible action, deadline and appellant ownership; encrypts the statement and
 * creates exactly one appeal per action for the appellant (idempotent by key).
 */
@Service
public final class SubmitAppealUseCase implements CreateAppealUseCase {
    /** Default appeal window from sanction start (configurable product policy). */
    public static final Duration DEFAULT_APPEAL_DEADLINE = Duration.ofDays(14);

    private final AppealRepository appeals;
    private final ModerationActionRepository actions;
    private final SensitiveNoteCipher statementCipher;
    private final Clock clock;
    private final Duration appealDeadline;
    private final Map<String, CreateAppealResult> idempotency = new ConcurrentHashMap<>();

    public SubmitAppealUseCase(
            AppealRepository appeals,
            ModerationActionRepository actions,
            SensitiveNoteCipher statementCipher,
            Clock clock) {
        this(appeals, actions, statementCipher, clock, DEFAULT_APPEAL_DEADLINE);
    }

    public SubmitAppealUseCase(
            AppealRepository appeals,
            ModerationActionRepository actions,
            SensitiveNoteCipher statementCipher,
            Clock clock,
            Duration appealDeadline) {
        this.appeals = Objects.requireNonNull(appeals, "appeals");
        this.actions = Objects.requireNonNull(actions, "actions");
        this.statementCipher = Objects.requireNonNull(statementCipher, "statementCipher");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.appealDeadline = Objects.requireNonNull(appealDeadline, "appealDeadline");
    }

    @Override
    @Transactional
    public CreateAppealResult createForOwnedAppealableActionIdempotently(
            CreateAppealCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID appellantId = actor.accountId().orElseThrow(AuthenticationFailureException::new);

        String idemKey = appellantId + ":" + command.idempotencyKey();
        CreateAppealResult cached = idempotency.get(idemKey);
        if (cached != null) {
            return cached;
        }

        ModerationAction action = actions
                .findById(command.moderationActionId())
                .orElseThrow(ObjectForbiddenException::new);

        if (!action.targetAccountId().equals(appellantId)) {
            throw new ObjectForbiddenException();
        }

        Instant now = clock.instant();
        Instant deadline = action.startsAt().plus(appealDeadline);
        if (now.isAfter(deadline)) {
            throw new StateConflictException();
        }

        // Only significant sanctions and warnings are appealable; INFORMATION is not
        ModerationAction.Type type = action.typeEnum();
        if (type == ModerationAction.Type.INFORMATION) {
            throw new StateConflictException();
        }

        // One open appeal per action for this appellant
        boolean alreadyAppealed = appeals.findActionAppeals(action.id()).stream()
                .anyMatch(a -> a.appellantAccountId().equals(appellantId)
                        && !a.stateEnum().isTerminal());
        if (alreadyAppealed) {
            throw new StateConflictException();
        }

        byte[] ciphertext = statementCipher.encrypt(command.statement());
        if (ciphertext == null || ciphertext.length == 0) {
            throw new IllegalArgumentException("statement encryption produced empty ciphertext");
        }

        Appeal appeal = appeals.submit(Appeal.submit(
                UUID.randomUUID(),
                action.id(),
                appellantId,
                ciphertext,
                now));

        CreateAppealResult result = new CreateAppealResult(
                appeal.id(),
                CreateAppealResult.Status.SUBMITTED,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
        idempotency.put(idemKey, result);
        return result;
    }
}
