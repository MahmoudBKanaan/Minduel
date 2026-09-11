package com.minduel.assessment.application;

import com.minduel.assessment.application.port.AssessmentCompletionEventPort;
import com.minduel.assessment.application.port.AssessmentCompletionEventPort.AssessmentCompletedEvent;
import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AffinityVectorProvenance;
import com.minduel.assessment.domain.AffinityVectorRepository;
import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemRepository;
import com.minduel.assessment.domain.AssessmentProgress;
import com.minduel.assessment.domain.AssessmentProgressRepository;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.AssessmentResponseRepository;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionLifecycle;
import com.minduel.assessment.domain.AssessmentVersionRepository;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ConsistencyPairRepository;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.ItemWeightRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Completes an assessment: locks progress, verifies 128 responses and quality rules, calculates the
 * affinity vector, persists the result and publishes completion atomically (KB FR-006 / §10).
 */
@Service
public class CompleteAssessmentUseCase {
    public static final String OPERATION = "assessment.complete";

    private final AssessmentVersionRepository versions;
    private final AssessmentItemRepository items;
    private final AssessmentProgressRepository progress;
    private final AssessmentResponseRepository responses;
    private final ConsistencyPairRepository consistencyPairs;
    private final ItemWeightRepository itemWeights;
    private final AffinityVectorRepository vectors;
    private final AssessmentQualityService qualityService;
    private final AssessmentCompletionEventPort events;
    private final Clock clock;

    public CompleteAssessmentUseCase(
            AssessmentVersionRepository versions,
            AssessmentItemRepository items,
            AssessmentProgressRepository progress,
            AssessmentResponseRepository responses,
            ConsistencyPairRepository consistencyPairs,
            ItemWeightRepository itemWeights,
            AffinityVectorRepository vectors,
            AssessmentQualityService qualityService,
            AssessmentCompletionEventPort events,
            Clock clock) {
        this.versions = Objects.requireNonNull(versions, "versions");
        this.items = Objects.requireNonNull(items, "items");
        this.progress = Objects.requireNonNull(progress, "progress");
        this.responses = Objects.requireNonNull(responses, "responses");
        this.consistencyPairs = Objects.requireNonNull(consistencyPairs, "consistencyPairs");
        this.itemWeights = Objects.requireNonNull(itemWeights, "itemWeights");
        this.vectors = Objects.requireNonNull(vectors, "vectors");
        this.qualityService = Objects.requireNonNull(qualityService, "qualityService");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Transactional
    public CompleteAssessmentResult complete(CompleteAssessmentCommand command, ActorContext actorContext) {
        if (command == null || actorContext == null || actorContext.correlationId() == null) {
            throw new IllegalArgumentException("Completion command and actor context are required");
        }
        if (actorContext.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        CompleteAssessmentResult result = completeOwnedCurrentRevision(command, actorContext);
        if (result == null
                || result.vectorVersionId() == null
                || result.qualityState() == null
                || result.completedAt() == null
                || (result.matchingEligible()
                        && result.qualityState() != CompleteAssessmentResult.QualityState.VALID)) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional
    public CompleteAssessmentResult completeOwnedCurrentRevision(
            CompleteAssessmentCommand command, ActorContext actorContext) {
        UUID accountId = actorContext.accountId().orElseThrow(AuthenticationFailureException::new);
        progress.lockOwner(accountId);

        Instant now = clock.instant();
        AssessmentVersion version =
                versions.findById(command.assessmentVersionId()).orElseThrow(ObjectForbiddenException::new);
        if (version.stage() != AssessmentVersionLifecycle.ACTIVE) {
            throw new ObjectForbiddenException();
        }

        AssessmentProgress state =
                progress.findLatest(accountId, version.id()).orElseThrow(ObjectForbiddenException::new);
        if (state.stage() == com.minduel.assessment.domain.AssessmentProgressStatus.COMPLETED) {
            var existing = vectors.findCurrentByAccount(accountId)
                    .filter(v -> v.assessmentVersionId().equals(version.id())).orElseThrow(StateConflictException::new);
            return new CompleteAssessmentResult(existing.id(),
                    existing.matchingEnabled() ? CompleteAssessmentResult.QualityState.VALID
                            : CompleteAssessmentResult.QualityState.REVIEW_REQUIRED,
                    OffsetDateTime.ofInstant(state.completedAt(), ZoneOffset.UTC), existing.matchingEnabled());
        }
        if (state.serverRevision() != command.expectedRevision()) {
            throw new StateConflictException();
        }

        List<AssessmentItem> catalogue = items.findByVersionOrdered(version.id());
        if (catalogue.size() != 128) {
            throw new StateConflictException();
        }
        List<AssessmentResponse> answers = responses.findByProgress(state.id());
        if (answers.size() != 128) {
            throw new StateConflictException();
        }
        Set<UUID> catalogueIds = new HashSet<>();
        for (AssessmentItem item : catalogue) {
            catalogueIds.add(item.id());
        }
        Set<UUID> answeredIds = new HashSet<>();
        for (AssessmentResponse response : answers) {
            if (!catalogueIds.contains(response.itemId())) {
                throw new StateConflictException();
            }
            if (!answeredIds.add(response.itemId())) {
                throw new StateConflictException();
            }
        }
        if (answeredIds.size() != 128) {
            throw new StateConflictException();
        }

        Map<UUID, List<ItemWeight>> weightsByItem = new HashMap<>();
        for (AssessmentItem item : catalogue) {
            List<ItemWeight> weights = itemWeights.findByItemOrdered(item.id());
            weightsByItem.put(item.id(), weights);
        }

        List<ConsistencyPair> pairs = consistencyPairs.findByVersion(version.id());
        AssessmentQualityService.QualityReport quality =
                qualityService.evaluate(catalogue, answers, pairs, weightsByItem);

        float[] values = qualityService.calculateVectorValues(catalogue, answers, weightsByItem);
        BigDecimal[] confidence = qualityService.confidenceFromCoverage(
                quality.coverageByDimension(), quality.consistency(), quality.answeredRatio());

        boolean matchingEligible = quality.matchingEligible();
        if (!progress.complete(state.id(), accountId, state.serverRevision(), state.clientRevision(), now)) {
            throw new StateConflictException();
        }

        vectors.findCurrentByAccount(accountId)
                .ifPresent(current -> vectors.supersedeCurrent(current.id(), accountId, now));

        // Ticket 2328: numeric vector is language-neutral; persist assessment language + calibration.
        // Language comes from the explicit completion command / session — never device locale.
        String assessmentLanguage =
                command.language() == null || command.language().isBlank() ? "en" : command.language();
        AffinityVectorProvenance provenance =
                AffinityVectorProvenance.of(AffinityVector32.zeros(), assessmentLanguage, version.algorithmVersion());
        Map<String, Object> flagsWithProvenance = provenance.toQualityFlags(quality.qualityFlags());
        AffinityVectorProvenance.requireProvenance(flagsWithProvenance);

        AffinityVector vector = vectors.create(new AffinityVector(
                UUID.randomUUID(),
                accountId,
                version.id(),
                "v1-" + version.semanticVersion(),
                version.algorithmVersion(),
                values,
                confidence,
                flagsWithProvenance,
                matchingEligible,
                now,
                null));

        events.publish(new AssessmentCompletedEvent(
                accountId,
                version.id(),
                state.id(),
                vector.id(),
                quality.qualityState().name(),
                matchingEligible,
                now,
                actorContext.correlationId()));

        CompleteAssessmentResult result = new CompleteAssessmentResult(
                vector.id(), quality.qualityState(), OffsetDateTime.ofInstant(now, ZoneOffset.UTC), matchingEligible);
        return result;
    }
}
