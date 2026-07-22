package com.minduel.assessment.application;

import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemRepository;
import com.minduel.assessment.domain.AssessmentProgress;
import com.minduel.assessment.domain.AssessmentProgressRepository;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.AssessmentResponseRepository;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionLifecycle;
import com.minduel.assessment.domain.AssessmentVersionRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Validates active version, item membership, binary answer, progress state, revision and
 * idempotency; upserts the answer and advances progress (KB FR-006).
 */
@Service
public class SaveAssessmentResponseUseCase {
    public static final String OPERATION = "assessment.response.save";

    private final AssessmentVersionRepository versions;
    private final AssessmentItemRepository items;
    private final AssessmentProgressRepository progress;
    private final AssessmentResponseRepository responses;
    private final Clock clock;
    private final ConcurrentHashMap<String, SaveAssessmentResponseResult> idempotency =
            new ConcurrentHashMap<>();

    public SaveAssessmentResponseUseCase(
            AssessmentVersionRepository versions,
            AssessmentItemRepository items,
            AssessmentProgressRepository progress,
            AssessmentResponseRepository responses,
            Clock clock) {
        this.versions = Objects.requireNonNull(versions, "versions");
        this.items = Objects.requireNonNull(items, "items");
        this.progress = Objects.requireNonNull(progress, "progress");
        this.responses = Objects.requireNonNull(responses, "responses");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public SaveAssessmentResponseResult save(SaveAssessmentResponseCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Assessment response command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        SaveAssessmentResponseResult result = saveOwnedActiveItem(command, actorContext);
        if (result == null
                || !command.itemId().equals(result.itemId())
                || command.answer() != result.answer()
                || result.savedAt() == null
                || result.serverRevision() < command.clientRevision()
                || result.progress() == null
                || result.progress().answeredItems() < 0
                || result.progress().answeredItems() > 100) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public SaveAssessmentResponseResult saveOwnedActiveItem(
            SaveAssessmentResponseCommand command, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        String idemKey = accountId + ":" + OPERATION + ":" + command.idempotencyKey();
        SaveAssessmentResponseResult replay = idempotency.get(idemKey);
        if (replay != null) {
            if (!replay.itemId().equals(command.itemId()) || replay.answer() != command.answer()) {
                throw new StateConflictException();
            }
            return replay;
        }

        Instant now = clock.instant();
        AssessmentVersion version = versions.findActive().stream()
                .filter(v -> v.id().equals(command.assessmentVersionId()))
                .filter(v -> v.stage() == AssessmentVersionLifecycle.ACTIVE)
                .findFirst()
                .or(() -> versions.findActive().stream()
                        .filter(v -> v.id().equals(command.assessmentVersionId()))
                        .findFirst())
                .orElseThrow(ObjectForbiddenException::new);
        if (version.stage() != AssessmentVersionLifecycle.ACTIVE) {
            throw new ObjectForbiddenException();
        }

        AssessmentItem item = items.findByVersionOrdered(version.id()).stream()
                .filter(i -> i.id().equals(command.itemId()))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);
        if (!item.assessmentVersionId().equals(version.id())) {
            throw new ObjectForbiddenException();
        }
        if (!"ACTIVE".equals(item.lifecycle())) {
            throw new ObjectForbiddenException();
        }

        short answer = (short) command.answer();
        if (answer != AssessmentResponse.ANSWER_NEGATIVE && answer != AssessmentResponse.ANSWER_POSITIVE) {
            throw new IllegalArgumentException("answer must be -1 or 1");
        }

        AssessmentProgress state = progress
                .findActive(accountId, version.id())
                .orElseGet(() -> progress.create(AssessmentProgress.start(
                        UUID.randomUUID(), accountId, version.id(), now)));
        if (!state.acceptsResponses()) {
            throw new ObjectForbiddenException();
        }
        if (command.clientRevision() < state.clientRevision()) {
            throw new StateConflictException();
        }

        UUID clientCommandId = commandIdFromKey(command.idempotencyKey());
        Optional<AssessmentResponse> byCommand =
                responses.findByProgressAndClientCommand(state.id(), clientCommandId);
        if (byCommand.isPresent()) {
            AssessmentResponse existing = byCommand.get();
            if (existing.itemId().equals(command.itemId()) && existing.answer() == answer) {
                SaveAssessmentResponseResult same = toResult(existing, state, command);
                idempotency.put(idemKey, same);
                return same;
            }
        }

        Optional<AssessmentResponse> byItem = responses.findByProgressAndItem(state.id(), command.itemId());
        AssessmentResponse saved;
        if (byItem.isEmpty()) {
            saved = responses.create(AssessmentResponse.capture(
                    UUID.randomUUID(), state.id(), command.itemId(), answer, clientCommandId, now));
        } else {
            AssessmentResponse current = byItem.get();
            AssessmentResponse replaced =
                    current.replaceBeforeCompletion(state, answer, clientCommandId, now);
            if (replaced == current && current.answer() == answer) {
                saved = current;
            } else if (!responses.revise(
                    current.id(),
                    state.id(),
                    current.updatedAt(),
                    answer,
                    clientCommandId,
                    now)) {
                throw new StateConflictException();
            } else {
                saved = new AssessmentResponse(
                        current.id(),
                        state.id(),
                        command.itemId(),
                        answer,
                        clientCommandId,
                        current.answeredAt(),
                        now);
            }
        }

        int newLastOrdinal = Math.max(state.lastOrdinal(), item.ordinal());
        if (!progress.advance(
                state.id(),
                accountId,
                state.serverRevision(),
                command.clientRevision(),
                newLastOrdinal,
                now)) {
            throw new StateConflictException();
        }

        AssessmentProgress after = progress
                .findActive(accountId, version.id())
                .orElseGet(() -> new AssessmentProgress(
                        state.id(),
                        accountId,
                        version.id(),
                        "IN_PROGRESS",
                        newLastOrdinal,
                        command.clientRevision(),
                        state.serverRevision() + 1,
                        state.startedAt(),
                        now,
                        null));

        SaveAssessmentResponseResult result = toResult(saved, after, command);
        // Ensure server revision is at least client revision (contract).
        if (result.serverRevision() < command.clientRevision()) {
            result = new SaveAssessmentResponseResult(
                    result.itemId(),
                    result.answer(),
                    result.savedAt(),
                    command.clientRevision(),
                    result.progress());
        }
        idempotency.put(idemKey, result);
        return result;
    }

    private SaveAssessmentResponseResult toResult(
            AssessmentResponse saved, AssessmentProgress state, SaveAssessmentResponseCommand command) {
        int answered = responses.countByProgress(state.id());
        Integer nextOrder = answered >= 100 || state.lastOrdinal() >= 100 ? null : state.lastOrdinal() + 1;
        if (nextOrder != null && nextOrder < 1) {
            nextOrder = 1;
        }
        boolean complete = answered >= 100;
        long serverRevision = Math.max(state.serverRevision(), command.clientRevision());
        return new SaveAssessmentResponseResult(
                saved.itemId(),
                saved.answer(),
                OffsetDateTime.ofInstant(saved.updatedAt(), ZoneOffset.UTC),
                serverRevision,
                new SaveAssessmentResponseResult.Progress(answered, nextOrder, complete));
    }

    private static UUID commandIdFromKey(String idempotencyKey) {
        try {
            return UUID.fromString(idempotencyKey);
        } catch (IllegalArgumentException ex) {
            return UUID.nameUUIDFromBytes(idempotencyKey.getBytes(StandardCharsets.UTF_8));
        }
    }
}
