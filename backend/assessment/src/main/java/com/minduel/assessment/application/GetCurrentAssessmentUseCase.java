package com.minduel.assessment.application;

import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemLocalisation;
import com.minduel.assessment.domain.AssessmentItemLocalisationRepository;
import com.minduel.assessment.domain.AssessmentItemRepository;
import com.minduel.assessment.domain.AssessmentProgress;
import com.minduel.assessment.domain.AssessmentProgressRepository;
import com.minduel.assessment.domain.AssessmentResponseRepository;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionLifecycle;
import com.minduel.assessment.domain.AssessmentVersionRepository;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Returns the active assessment wording, options and progress in one requested language. Never
 * exposes weights, reverse keys, stable keys or consistency metadata (KB FR-006 / privacy).
 */
@Service
public class GetCurrentAssessmentUseCase {
    private final AssessmentVersionRepository versions;
    private final AssessmentItemRepository items;
    private final AssessmentItemLocalisationRepository localisations;
    private final AssessmentProgressRepository progress;
    private final AssessmentResponseRepository responses;
    private final Clock clock;

    public GetCurrentAssessmentUseCase(
            AssessmentVersionRepository versions,
            AssessmentItemRepository items,
            AssessmentItemLocalisationRepository localisations,
            AssessmentProgressRepository progress,
            AssessmentResponseRepository responses,
            Clock clock) {
        this.versions = Objects.requireNonNull(versions, "versions");
        this.items = Objects.requireNonNull(items, "items");
        this.localisations = Objects.requireNonNull(localisations, "localisations");
        this.progress = Objects.requireNonNull(progress, "progress");
        this.responses = Objects.requireNonNull(responses, "responses");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Transactional
    public GetAssessmentResult get(GetAssessmentQuery query, ActorContext actorContext) {
        if (query == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Assessment query and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        GetAssessmentResult result = getActiveForOwner(query, actorContext);
        return validatePublicShape(result);
    }

    @Transactional
    public GetAssessmentResult getActiveForOwner(GetAssessmentQuery query, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        progress.lockOwner(accountId);
        String language = query.language().name();

        AssessmentVersion active = versions.findActive().stream()
                .filter(v -> v.stage() == AssessmentVersionLifecycle.ACTIVE)
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);

        AssessmentProgress state = progress.findLatest(accountId, active.id())
                .orElseGet(() -> progress.create(
                        AssessmentProgress.start(UUID.randomUUID(), accountId, active.id(), clock.instant())));

        List<AssessmentItem> catalogue = items.findByVersionOrdered(active.id());
        if (catalogue.isEmpty()) {
            throw new StateConflictException();
        }

        var savedAnswers = responses.findByProgress(state.id()).stream().collect(
                java.util.stream.Collectors.toMap(com.minduel.assessment.domain.AssessmentResponse::itemId,
                        answer -> (int) answer.answer()));
        boolean complete = state.stage().name().equals("COMPLETED");
        int answered = complete ? 128 : savedAnswers.size();
        var batch = com.minduel.assessment.domain.AssessmentBatch.of(progress.completedGames(state), answered);
        List<AssessmentItem> batchItems = catalogue.stream()
                .filter(item -> "ACTIVE".equals(item.lifecycle())
                        && item.ordinal() >= batch.startOrder()
                        && item.ordinal() <= batch.endOrder())
                .toList();
        List<UUID> batchItemIds = batchItems.stream().map(AssessmentItem::id).toList();
        Map<UUID, AssessmentItemLocalisation> preferred = localisations
                .findByItemsAndLanguage(batchItemIds, language)
                .stream()
                .collect(java.util.stream.Collectors.toMap(AssessmentItemLocalisation::assessmentItemId, value -> value));
        Map<UUID, AssessmentItemLocalisation> english = "en".equals(language)
                ? Map.of()
                : localisations.findByItemsAndLanguage(
                                batchItemIds.stream().filter(id -> !preferred.containsKey(id)).toList(), "en")
                        .stream()
                        .collect(java.util.stream.Collectors.toMap(
                                AssessmentItemLocalisation::assessmentItemId, value -> value));

        List<GetAssessmentResult.Item> publicItems = new ArrayList<>();
        for (AssessmentItem item : batchItems) {
            // Catalogue items in production are ACTIVE; never surface reverseKey/stableKey/weights.
            AssessmentItemLocalisation text = preferred.get(item.id());
            String contentLanguage = text == null ? "en" : language;
            if (text == null) text = english.get(item.id());
            if (text == null) {
                throw new StateConflictException();
            }
            publicItems.add(new GetAssessmentResult.Item(
                    item.id(), item.ordinal(), text.wording(), text.optionA(), text.optionB(),
                    (item.ordinal() - 1) / 4 + 1, savedAnswers.get(item.id()), contentLanguage));
        }
        Integer nextOrder = publicItems.stream().filter(item -> !savedAnswers.containsKey(item.id()))
                .map(GetAssessmentResult.Item::order).min(Integer::compareTo).orElse(null);
        if (complete || batch.gameReady()) nextOrder = null;
        return new GetAssessmentResult(active.id(), 128,
                new GetAssessmentResult.Progress(answered, nextOrder, complete, state.serverRevision(),
                        batch.startOrder(), batch.endOrder(), batch.gameReady()), publicItems);

    }

    private static GetAssessmentResult validatePublicShape(GetAssessmentResult result) {
        if (result == null
                || result.assessmentVersionId() == null
                || result.totalItems() != 128
                || result.progress() == null
                || result.progress().answeredItems() < 0
                || result.progress().answeredItems() > 128
                || result.items().isEmpty()
                || result.items().size() > 8
                || result.items().stream()
                        .anyMatch(item -> item == null
                                || item.id() == null
                                || item.order() < 1
                                || item.order() > 128
                                || item.wording() == null
                                || item.wording().isBlank()
                                || item.optionA() == null
                                || item.optionA().isBlank()
                                || item.optionB() == null
                                || item.optionB().isBlank())
                || new HashSet<>(result.items().stream()
                                        .map(GetAssessmentResult.Item::id)
                                        .toList())
                                .size()
                        != result.items().size()
                || new HashSet<>(result.items().stream()
                                        .map(GetAssessmentResult.Item::order)
                                        .toList())
                                .size()
                        != result.items().size()) {
            throw new StateConflictException();
        }
        // Defence in depth: ensure no weight/key fields exist on public DTO shape (compile-time).
        return result;
    }
}
