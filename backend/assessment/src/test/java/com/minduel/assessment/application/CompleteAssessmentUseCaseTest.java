package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.port.AssessmentCompletionEventPort;
import com.minduel.assessment.application.port.AssessmentCompletionEventPort.AssessmentCompletedEvent;
import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVectorRepository;
import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemRepository;
import com.minduel.assessment.domain.AssessmentProgress;
import com.minduel.assessment.domain.AssessmentProgressRepository;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.AssessmentResponseRepository;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionRepository;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ConsistencyPairRepository;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.ItemWeightRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CompleteAssessmentUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81ce0");
    private static final Instant NOW = Instant.parse("2026-07-25T18:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "2".repeat(64);

    private InMemoryVersions versions;
    private InMemoryItems items;
    private InMemoryProgress progress;
    private InMemoryResponses responses;
    private InMemoryPairs pairs;
    private InMemoryWeights weights;
    private InMemoryVectors vectors;
    private RecordingEvents events;
    private CompleteAssessmentUseCase useCase;
    private UUID accountId;
    private UUID versionId;
    private UUID progressId;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        items = new InMemoryItems();
        progress = new InMemoryProgress();
        responses = new InMemoryResponses();
        pairs = new InMemoryPairs();
        weights = new InMemoryWeights();
        vectors = new InMemoryVectors();
        events = new RecordingEvents();
        useCase = new CompleteAssessmentUseCase(
                versions,
                items,
                progress,
                responses,
                pairs,
                weights,
                vectors,
                new AssessmentQualityService(),
                events,
                CLOCK);
        accountId = UUID.randomUUID();
        versionId = UUID.randomUUID();
        progressId = UUID.randomUUID();
        versions.create(new AssessmentVersion(
                versionId,
                "1.0.0",
                "ACTIVE",
                100,
                "affinity-v1",
                HASH,
                UUID.randomUUID(),
                NOW.minusSeconds(10),
                NOW.minusSeconds(100)));
        progress.create(new AssessmentProgress(
                progressId,
                accountId,
                versionId,
                "IN_PROGRESS",
                100,
                100,
                100,
                NOW.minusSeconds(1000),
                NOW.minusSeconds(1),
                null));
        for (int i = 1; i <= 100; i++) {
            AssessmentItem item = item(versionId, i);
            items.create(item);
            for (short d = 1; d <= 32; d++) {
                weights.create(new ItemWeight(item.id(), d, BigDecimal.valueOf(0.05)));
            }
            responses.create(AssessmentResponse.capture(
                    UUID.randomUUID(),
                    progressId,
                    item.id(),
                    AssessmentResponse.ANSWER_POSITIVE,
                    UUID.randomUUID(),
                    NOW.minusSeconds(50)));
        }
    }

    @Test
    void requiresAuthenticatedOwner() {
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.complete(validCommand(), actor));
    }

    @Test
    void rejectsNegativeExpectedRevision() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompleteAssessmentCommand(UUID.randomUUID(), -1, "complete-assessment-key-01"));
    }

    @Test
    void completesAtomicallyWithVectorAndEvent() {
        CompleteAssessmentResult result = useCase.complete(validCommand(), authenticatedActor());
        assertEquals(CompleteAssessmentResult.QualityState.VALID, result.qualityState());
        assertTrue(result.matchingEligible());
        assertTrue(vectors.findCurrentByAccount(accountId).isPresent());
        assertEquals(1, events.published.size());
        assertEquals("VALID", events.published.getFirst().qualityState());
        assertFalse(progress.findActive(accountId, versionId).isPresent());
        assertEquals("COMPLETED", progress.byId.get(progressId).status());
    }

    @Test
    void rejectsIncompleteResponses() {
        responses.byProgress.get(progressId).removeFirst();
        assertThrows(StateConflictException.class, () -> useCase.complete(validCommand(), authenticatedActor()));
        assertTrue(events.published.isEmpty());
        assertTrue(vectors.current.isEmpty());
    }

    @Test
    void rejectsRevisionConflict() {
        assertThrows(
                StateConflictException.class,
                () -> useCase.complete(
                        new CompleteAssessmentCommand(versionId, 99, "complete-assessment-key-rev"),
                        authenticatedActor()));
    }

    @Test
    void rejectsMatchingEligibilityForInvalidQualityOutcomeContract() {
        // Domain service never returns matchingEligible=true for RETAKE; contract still enforced.
        CompleteAssessmentUseCase broken = new CompleteAssessmentUseCase(
                versions,
                items,
                progress,
                responses,
                pairs,
                weights,
                vectors,
                new AssessmentQualityService() {
                    @Override
                    public QualityReport evaluate(
                            List<AssessmentItem> items,
                            List<AssessmentResponse> responses,
                            List<ConsistencyPair> consistencyPairs,
                            Map<UUID, List<ItemWeight>> weightsByItem) {
                        QualityReport base = super.evaluate(items, responses, consistencyPairs, weightsByItem);
                        return new QualityReport(
                                base.answeredRatio(),
                                base.consistency(),
                                base.weightedContradictionRate(),
                                base.coverageByDimension(),
                                base.qualityFlags(),
                                CompleteAssessmentResult.QualityState.RETAKE_REQUIRED);
                    }
                },
                events,
                CLOCK);
        // complete() post-condition: matchingEligible true requires VALID
        // Our completeOwned sets matchingEligible from quality.matchingEligible() which is false for RETAKE.
        CompleteAssessmentResult result = broken.complete(validCommand(), authenticatedActor());
        assertEquals(CompleteAssessmentResult.QualityState.RETAKE_REQUIRED, result.qualityState());
        assertFalse(result.matchingEligible());
    }

    @Test
    void idempotentCompletion() {
        CompleteAssessmentCommand command = validCommand();
        CompleteAssessmentResult first = useCase.complete(command, authenticatedActor());
        CompleteAssessmentResult second = useCase.complete(command, authenticatedActor());
        assertEquals(first.vectorVersionId(), second.vectorVersionId());
        assertEquals(1, events.published.size());
    }

    private CompleteAssessmentCommand validCommand() {
        return new CompleteAssessmentCommand(versionId, 100, "complete-assessment-key-01");
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    private static AssessmentItem item(UUID versionId, int ordinal) {
        List<BigDecimal> w = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            w.add(BigDecimal.ZERO);
        }
        UUID id = UUID.randomUUID();
        return AssessmentItem.withWeights(
                AssessmentItem.metadata(id, versionId, "item." + ordinal, ordinal, false, BigDecimal.ONE, "DRAFT"), w);
    }

    static final class InMemoryVersions implements AssessmentVersionRepository {
        final Map<UUID, AssessmentVersion> byId = new ConcurrentHashMap<>();

        @Override
        public AssessmentVersion create(AssessmentVersion version) {
            byId.put(version.id(), version);
            return version;
        }

        @Override
        public Optional<AssessmentVersion> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<AssessmentVersion> findBySemanticVersion(String semanticVersion) {
            return Optional.empty();
        }

        @Override
        public List<AssessmentVersion> findActive() {
            return byId.values().stream()
                    .filter(v -> "ACTIVE".equals(v.lifecycle()))
                    .toList();
        }

        @Override
        public boolean activate(UUID id, String expectedLifecycle, UUID approvedBy, Instant publishedAt) {
            return false;
        }
    }

    static final class InMemoryItems implements AssessmentItemRepository {
        final Map<UUID, AssessmentItem> byId = new ConcurrentHashMap<>();

        @Override
        public AssessmentItem create(AssessmentItem item) {
            AssessmentItem active = AssessmentItem.withWeights(
                    AssessmentItem.metadata(
                            item.id(),
                            item.assessmentVersionId(),
                            item.stableKey(),
                            item.ordinal(),
                            item.reverseKey(),
                            item.itemQuality(),
                            "ACTIVE"),
                    item.signedWeights());
            byId.put(active.id(), active);
            return active;
        }

        @Override
        public Optional<AssessmentItem> findByVersionAndStableKey(UUID assessmentVersionId, String stableKey) {
            return Optional.empty();
        }

        @Override
        public List<AssessmentItem> findByVersionOrdered(UUID assessmentVersionId) {
            return byId.values().stream()
                    .filter(i -> i.assessmentVersionId().equals(assessmentVersionId))
                    .sorted((a, b) -> Integer.compare(a.ordinal(), b.ordinal()))
                    .toList();
        }
    }

    static final class InMemoryProgress implements AssessmentProgressRepository {
        final Map<UUID, AssessmentProgress> byId = new ConcurrentHashMap<>();

        @Override
        public AssessmentProgress create(AssessmentProgress state) {
            byId.put(state.id(), state);
            return state;
        }

        @Override
        public Optional<AssessmentProgress> findActive(UUID accountId, UUID assessmentVersionId) {
            return byId.values().stream()
                    .filter(p -> p.accountId().equals(accountId)
                            && p.assessmentVersionId().equals(assessmentVersionId)
                            && p.isInProgress())
                    .findFirst();
        }

        @Override
        public boolean advance(
                UUID id,
                UUID accountId,
                long expectedServerRevision,
                long clientRevision,
                int lastOrdinal,
                Instant updatedAt) {
            return false;
        }

        @Override
        public boolean complete(
                UUID id, UUID accountId, long expectedServerRevision, long clientRevision, Instant completedAt) {
            AssessmentProgress current = byId.get(id);
            if (current == null || !current.isInProgress() || current.serverRevision() != expectedServerRevision) {
                return false;
            }
            byId.put(id, current.complete(expectedServerRevision, clientRevision, completedAt));
            return true;
        }
    }

    static final class InMemoryResponses implements AssessmentResponseRepository {
        final Map<UUID, List<AssessmentResponse>> byProgress = new ConcurrentHashMap<>();

        @Override
        public AssessmentResponse create(AssessmentResponse response) {
            byProgress
                    .computeIfAbsent(response.progressId(), k -> new ArrayList<>())
                    .add(response);
            return response;
        }

        @Override
        public Optional<AssessmentResponse> findByProgressAndItem(UUID progressId, UUID itemId) {
            return Optional.empty();
        }

        @Override
        public Optional<AssessmentResponse> findByProgressAndClientCommand(UUID progressId, UUID clientCommandId) {
            return Optional.empty();
        }

        @Override
        public int countByProgress(UUID progressId) {
            return byProgress.getOrDefault(progressId, List.of()).size();
        }

        @Override
        public List<AssessmentResponse> findByProgress(UUID progressId) {
            return List.copyOf(byProgress.getOrDefault(progressId, List.of()));
        }

        @Override
        public boolean revise(
                UUID id,
                UUID progressId,
                Instant expectedUpdatedAt,
                short answer,
                UUID clientCommandId,
                Instant updatedAt) {
            return false;
        }
    }

    static final class InMemoryPairs implements ConsistencyPairRepository {
        @Override
        public ConsistencyPair create(ConsistencyPair pair) {
            return pair;
        }

        @Override
        public List<ConsistencyPair> findByVersion(UUID assessmentVersionId) {
            return List.of();
        }

        @Override
        public List<ConsistencyPair> findByVersionAndItem(UUID assessmentVersionId, UUID assessmentItemId) {
            return List.of();
        }
    }

    static final class InMemoryWeights implements ItemWeightRepository {
        final Map<UUID, List<ItemWeight>> byItem = new ConcurrentHashMap<>();

        @Override
        public ItemWeight create(ItemWeight weight) {
            byItem.computeIfAbsent(weight.assessmentItemId(), k -> new ArrayList<>())
                    .add(weight);
            return weight;
        }

        @Override
        public List<ItemWeight> findByItemOrdered(UUID assessmentItemId) {
            return byItem.getOrDefault(assessmentItemId, List.of());
        }

        @Override
        public long countByItem(UUID assessmentItemId) {
            return findByItemOrdered(assessmentItemId).size();
        }
    }

    static final class InMemoryVectors implements AffinityVectorRepository {
        final Map<UUID, AffinityVector> current = new ConcurrentHashMap<>();
        final Map<UUID, AffinityVector> byId = new ConcurrentHashMap<>();

        @Override
        public AffinityVector create(AffinityVector vector) {
            byId.put(vector.id(), vector);
            current.put(vector.accountId(), vector);
            return vector;
        }

        @Override
        public Optional<AffinityVector> findCurrentByAccount(UUID accountId) {
            return Optional.ofNullable(current.get(accountId));
        }

        @Override
        public Optional<AffinityVector> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<AffinityVector> findCurrentMatchingEnabled() {
            return List.of();
        }

        @Override
        public boolean supersedeCurrent(UUID id, UUID accountId, Instant supersededAt) {
            AffinityVector existing = byId.get(id);
            if (existing == null || !existing.accountId().equals(accountId)) {
                return false;
            }
            AffinityVector superseded = new AffinityVector(
                    existing.id(),
                    existing.accountId(),
                    existing.assessmentVersionId(),
                    existing.vectorVersion(),
                    existing.algorithmVersion(),
                    existing.values(),
                    existing.confidenceValues(),
                    existing.qualityFlags(),
                    false,
                    existing.createdAt(),
                    supersededAt);
            byId.put(id, superseded);
            current.remove(accountId);
            return true;
        }

        @Override
        public boolean updateMatchingEnabled(UUID accountId, boolean matchingEnabled) {
            AffinityVector existing = current.get(accountId);
            if (existing == null) {
                return false;
            }
            AffinityVector updated = new AffinityVector(
                    existing.id(),
                    existing.accountId(),
                    existing.assessmentVersionId(),
                    existing.vectorVersion(),
                    existing.algorithmVersion(),
                    existing.values(),
                    existing.confidenceValues(),
                    existing.qualityFlags(),
                    matchingEnabled,
                    existing.createdAt(),
                    existing.supersededAt());
            byId.put(updated.id(), updated);
            current.put(accountId, updated);
            return true;
        }
    }

    static final class RecordingEvents implements AssessmentCompletionEventPort {
        final List<AssessmentCompletedEvent> published = new ArrayList<>();

        @Override
        public void publish(AssessmentCompletedEvent event) {
            published.add(event);
        }
    }
}
