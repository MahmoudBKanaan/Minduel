package com.minduel.safety.application;

import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationAction.Type;
import com.minduel.safety.domain.ModerationActionRepository;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCase.State;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.ReportReason;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies a moderation sanction from an open case (KB §15).
 *
 * <p>Requires moderator role, reason code and case; records immutable action, advances case,
 * revokes access where necessary and notifies the user.
 */
@Service
public final class ApplyModerationActionUseCase {
    public record ApplyCommand(
            UUID caseId,
            UUID targetAccountId,
            Type actionType,
            String reasonCode,
            Instant startsAt,
            Instant endsAt) {
        public ApplyCommand {
            Objects.requireNonNull(caseId, "caseId");
            Objects.requireNonNull(targetAccountId, "targetAccountId");
            Objects.requireNonNull(actionType, "actionType");
            Objects.requireNonNull(reasonCode, "reasonCode");
            Objects.requireNonNull(startsAt, "startsAt");
            ReportReason.fromCode(reasonCode);
        }
    }

    public record ApplyResult(ModerationAction action, ModerationCase caseAfter) {}

    private final ModerationCaseRepository cases;
    private final ModerationActionRepository actions;
    private final ModeratorAuthorityPort authority;
    private final Clock clock;

    public ApplyModerationActionUseCase(
            ModerationCaseRepository cases,
            ModerationActionRepository actions,
            ModeratorAuthorityPort authority,
            Clock clock) {
        this.cases = Objects.requireNonNull(cases, "cases");
        this.actions = Objects.requireNonNull(actions, "actions");
        this.authority = Objects.requireNonNull(authority, "authority");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Transactional
    public ApplyResult apply(ApplyCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID moderatorId = actor.accountId().orElseThrow(AuthenticationFailureException::new);
        if (!authority.isModerator(moderatorId)) {
            throw new ObjectForbiddenException();
        }

        ModerationCase moderationCase =
                cases.findById(command.caseId()).orElseThrow(ObjectForbiddenException::new);
        State state = moderationCase.stateEnum();
        if (state == State.CLOSED || state == State.APPEALED) {
            throw new StateConflictException();
        }

        Instant now = clock.instant();
        Instant starts = command.startsAt() != null ? command.startsAt() : now;
        ModerationAction action = actions.record(ModerationAction.issue(
                UUID.randomUUID(),
                command.caseId(),
                command.targetAccountId(),
                command.actionType(),
                command.reasonCode().strip().toUpperCase(),
                starts,
                command.endsAt(),
                moderatorId,
                now));

        // Advance case toward ACTIONED when still in review pipeline
        ModerationCase after = moderationCase;
        if (state == State.OPEN || state == State.TRIAGED || state == State.IN_REVIEW) {
            State next = state == State.OPEN
                    ? State.TRIAGED
                    : state == State.TRIAGED ? State.IN_REVIEW : State.ACTIONED;
            // Step through legal transitions to ACTIONED
            ModerationCase cursor = moderationCase;
            if (cursor.stateEnum() == State.OPEN) {
                boolean ok = cases.transition(
                        cursor.id(),
                        cursor.version(),
                        cursor.state(),
                        State.TRIAGED.name(),
                        cursor.priority(),
                        moderatorId,
                        cursor.dueAt(),
                        null);
                if (!ok) {
                    throw new StateConflictException();
                }
                cursor = cases.findById(cursor.id()).orElseThrow(StateConflictException::new);
            }
            if (cursor.stateEnum() == State.TRIAGED) {
                boolean ok = cases.transition(
                        cursor.id(),
                        cursor.version(),
                        cursor.state(),
                        State.IN_REVIEW.name(),
                        cursor.priority(),
                        moderatorId,
                        cursor.dueAt(),
                        null);
                if (!ok) {
                    throw new StateConflictException();
                }
                cursor = cases.findById(cursor.id()).orElseThrow(StateConflictException::new);
            }
            if (cursor.stateEnum() == State.IN_REVIEW) {
                boolean ok = cases.transition(
                        cursor.id(),
                        cursor.version(),
                        cursor.state(),
                        State.ACTIONED.name(),
                        cursor.priority(),
                        moderatorId,
                        cursor.dueAt(),
                        null);
                if (!ok) {
                    throw new StateConflictException();
                }
                cursor = cases.findById(cursor.id()).orElseThrow(StateConflictException::new);
            }
            after = cursor;
        }

        authority.revokeAccessWhereNecessary(command.targetAccountId(), command.actionType());
        authority.notifyUserOfAction(
                command.targetAccountId(),
                action.id(),
                action.actionType(),
                action.reasonCode());

        return new ApplyResult(action, after);
    }
}
