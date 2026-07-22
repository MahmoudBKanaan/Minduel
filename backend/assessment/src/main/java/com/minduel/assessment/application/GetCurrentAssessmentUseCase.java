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
        String language = query.language().name();

        AssessmentVersion active = versions.findActive().stream()
                .filter(v -> v.stage() == AssessmentVersionLifecycle.ACTIVE)
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);

        AssessmentProgress state = progress.findActive(accountId, active.id())
                .orElseGet(() -> progress.create(
                        AssessmentProgress.start(UUID.randomUUID(), accountId, active.id(), clock.instant())));

        List<AssessmentItem> catalogue = items.findByVersionOrdered(active.id());
        if (catalogue.isEmpty()) {
            throw new StateConflictException();
        }

        List<GetAssessmentResult.Item> publicItems = new ArrayList<>();
        for (AssessmentItem item : catalogue) {
            // Catalogue items in production are ACTIVE; never surface reverseKey/stableKey/weights.
            if (!"ACTIVE".equals(item.lifecycle())) {
                continue;
            }
            Optional<AssessmentItemLocalisation> loc = localisations.findByItemAndLanguage(item.id(), language);
            if (loc.isEmpty()) {
                throw new StateConflictException();
            }
            AssessmentItemLocalisation text = loc.get();
            publicItems.add(new GetAssessmentResult.Item(
                    item.id(), item.ordinal(), text.wording(), text.optionA(), text.optionB()));
        }

        int answered = responses.countByProgress(state.id());
        Integer nextOrder = state.lastOrdinal() >= 100 ? null : state.lastOrdinal() + 1;
        if (answered >= 100) {
            nextOrder = null;
        } else if (nextOrder != null && nextOrder < 1) {
            nextOrder = 1;
        }
        boolean complete = answered >= 100 || state.stage().name().equals("COMPLETED");

        return new GetAssessmentResult(
                active.id(), 100, new GetAssessmentResult.Progress(answered, nextOrder, complete), publicItems);
    }

    private static GetAssessmentResult validatePublicShape(GetAssessmentResult result) {
        if (result == null
                || result.assessmentVersionId() == null
                || result.totalItems() != 100
                || result.progress() == null
                || result.progress().answeredItems() < 0
                || result.progress().answeredItems() > 100
                || result.items().isEmpty()
                || result.items().size() > 100
                || result.items().stream()
                        .anyMatch(item -> item == null
                                || item.id() == null
                                || item.order() < 1
                                || item.order() > 100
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
