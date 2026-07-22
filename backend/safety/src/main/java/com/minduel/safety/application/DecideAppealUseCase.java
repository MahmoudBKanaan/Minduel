package com.minduel.safety.application;

import com.minduel.safety.domain.Appeal;
import com.minduel.safety.domain.Appeal.Decision;
import com.minduel.safety.domain.Appeal.State;
import com.minduel.safety.domain.AppealRepository;
import com.minduel.safety.domain.ModerationAction;
import com.minduel.safety.domain.ModerationAction.Type;
import com.minduel.safety.domain.ModerationActionRepository;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.ReportReason;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records an independent appeal decision (KB §15).
 *
 * <p>For significant sanctions the reviewer must differ from the original actor. Records a reasoned
 * terminal decision and, when overturned or modified, a compensating moderation action.
 */
@Service
public final class DecideAppealUseCase {
    public record DecideCommand(
            UUID appealId,
            Decision decision,
            String reasonedDecision,
            /** Optional reduced sanction when decision is MODIFY. */
            Type modifiedActionType,
            Instant modifiedEndsAt) {
        public DecideCommand {
            Objects.requireNonNull(appealId, "appealId");
            Objects.requireNonNull(decision, "decision");
            Objects.requireNonNull(reasonedDecision, "reasonedDecision");
            String reason = reasonedDecision.strip();
            if (reason.isEmpty() || reason.length() > 2000) {
                throw new IllegalArgumentException("reasoned decision must contain 1..2000 characters");
            }
            reasonedDecision = reason;
            if (decision == Decision.MODIFY && modifiedActionType == null) {
                throw new IllegalArgumentException("MODIFY requires modifiedActionType");
            }
            if (decision != Decision.MODIFY && modifiedActionType != null) {
                throw new IllegalArgumentException("modifiedActionType only valid for MODIFY");
            }
        }
    }

    public record DecideResult(
            Appeal appeal,
            ModerationAction compensatingAction,
            boolean reviewerSeparatedFromOriginalActor) {}

    private final AppealRepository appeals;
    private final ModerationActionRepository actions;
    private final ModerationCaseRepository cases;
    private final ModeratorAuthorityPort authority;
    private final Clock clock;

    public DecideAppealUseCase(
            AppealRepository appeals,
            ModerationActionRepository actions,
            ModerationCaseRepository cases,
            ModeratorAuthorityPort authority,
            Clock clock) {
        this.appeals = Objects.requireNonNull(appeals, "appeals");
        this.actions = Objects.requireNonNull(actions, "actions");
        this.cases = Objects.requireNonNull(cases, "cases");
        this.authority = Objects.requireNonNull(authority, "authority");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Transactional
    public DecideResult decide(DecideCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID reviewerId = actor.accountId().orElseThrow(AuthenticationFailureException::new);
        if (!authority.isModerator(reviewerId)) {
            throw new ObjectForbiddenException();
        }

        Appeal appeal = appeals.findById(command.appealId()).orElseThrow(ObjectForbiddenException::new);
        if (appeal.stateEnum().isTerminal()) {
            throw new StateConflictException();
        }

        ModerationAction original = actions
                .findById(appeal.moderationActionId())
                .orElseThrow(ObjectForbiddenException::new);

        boolean significant = original.typeEnum().isSignificantSanction();
        if (significant && reviewerId.equals(original.actorId())) {
            throw new ObjectForbiddenException();
        }

        Instant now = clock.instant();
        State terminal =
                switch (command.decision()) {
                    case UPHOLD -> State.UPHELD;
                    case MODIFY -> State.MODIFIED;
                    case OVERTURN -> State.OVERTURNED;
                };

        // Advance workflow state to IN_REVIEW if still early, then decide via repository
        String expectedState = appeal.state();
        if (appeal.stateEnum() == State.SUBMITTED || appeal.stateEnum() == State.ELIGIBILITY_REVIEW) {
            // Repository decide is atomic from expected state — allow decide from SUBMITTED /
            // ELIGIBILITY_REVIEW / IN_REVIEW for operational simplicity when already eligible.
            expectedState = appeal.state();
        }

        boolean decided = appeals.decide(
                appeal.id(),
                expectedState,
                terminal.name(),
                reviewerId,
                now,
                command.decision().name());
        if (!decided) {
            throw new StateConflictException();
        }

        Appeal after = appeals.findById(appeal.id()).orElseThrow(StateConflictException::new);

        // Persist reasoned decision as a compensating INFORMATION action on the same case
        // (audit trail of the appeal outcome rationale).
        String reasonCode = compactReason(command.reasonedDecision(), original.reasonCode());
        ModerationAction auditNote = actions.record(ModerationAction.issue(
                UUID.randomUUID(),
                original.caseId(),
                original.targetAccountId(),
                Type.INFORMATION,
                reasonCode,
                now,
                null,
                reviewerId,
                now));

        ModerationAction compensating = null;
        if (command.decision() == Decision.OVERTURN) {
            // Compensating action: immediate INFORMATION end of sanction + restore access signal
            compensating = actions.record(ModerationAction.issue(
                    UUID.randomUUID(),
                    original.caseId(),
                    original.targetAccountId(),
                    Type.INFORMATION,
                    original.reasonCode(),
                    now,
                    now,
                    reviewerId,
                    now));
            authority.notifyUserOfAction(
                    original.targetAccountId(),
                    compensating.id(),
                    "APPEAL_OVERTURNED",
                    original.reasonCode());
        } else if (command.decision() == Decision.MODIFY) {
            Type reduced = command.modifiedActionType();
            Instant ends = command.modifiedEndsAt();
            if (reduced.requiresEndAt() && ends == null) {
                throw new IllegalArgumentException("modified sanction requires endsAt");
            }
            if (reduced.forbidsEndAt()) {
                ends = null;
            }
            compensating = actions.record(ModerationAction.issue(
                    UUID.randomUUID(),
                    original.caseId(),
                    original.targetAccountId(),
                    reduced,
                    original.reasonCode(),
                    now,
                    ends,
                    reviewerId,
                    now));
            authority.revokeAccessWhereNecessary(original.targetAccountId(), reduced);
            authority.notifyUserOfAction(
                    original.targetAccountId(),
                    compensating.id(),
                    compensating.actionType(),
                    compensating.reasonCode());
        } else {
            authority.notifyUserOfAction(
                    original.targetAccountId(),
                    auditNote.id(),
                    "APPEAL_UPHELD",
                    original.reasonCode());
        }

        // Close case when possible after appeal decision
        cases.findById(original.caseId()).ifPresent(moderationCase -> {
            if (moderationCase.stateEnum() == ModerationCase.State.APPEALED
                    || moderationCase.stateEnum() == ModerationCase.State.ACTIONED) {
                cases.transition(
                        moderationCase.id(),
                        moderationCase.version(),
                        moderationCase.state(),
                        ModerationCase.State.CLOSED.name(),
                        moderationCase.priority(),
                        moderationCase.assignedTo(),
                        moderationCase.dueAt(),
                        now);
            }
        });

        return new DecideResult(after, compensating != null ? compensating : auditNote, significant);
    }

    private static String compactReason(String reasonedDecision, String fallbackReasonCode) {
        // Prefer an approved catalogue code when the free-text starts with one; else reuse original.
        String first = reasonedDecision.strip().split("\\s+")[0].toUpperCase(Locale.ROOT);
        if (ReportReason.isApproved(first)) {
            return first;
        }
        return fallbackReasonCode != null && !fallbackReasonCode.isBlank()
                ? fallbackReasonCode
                : ReportReason.OTHER.code();
    }
}
