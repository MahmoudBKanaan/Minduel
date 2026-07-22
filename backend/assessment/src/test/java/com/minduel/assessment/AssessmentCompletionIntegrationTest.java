package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.AssessmentQualityService;
import com.minduel.assessment.application.CompleteAssessmentCommand;
import com.minduel.assessment.application.CompleteAssessmentResult;
import com.minduel.assessment.application.CompleteAssessmentUseCase;
import com.minduel.assessment.application.StateConflictException;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integration-style completion: 100 responses → affinity vector as one logical transaction, with
 * rollback of side effects when calculation fails (KB FR-006 / §10.4).
 */
final class AssessmentCompletionIntegrationTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cf1");
    private static final Instant NOW = Instant.parse("2026-07-27T15:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "3".repeat(64);

    private InMemoryVersions versions;
    private InMemoryItems items;
    private InMemoryProgress progress;
    private InMemoryResponses responses;
    private InMemoryPairs pairs;
    private InMemoryWeights weights;
    private InMemoryVectors vectors;
    private RecordingEvents events;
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
        accountId = UUID.randomUUID();
        versionId = UUID.randomUUID();
        progressId = UUID.randomUUID();
        seedHundredAnsweredAssessment();
    }

    @Test
    void completesHundredResponsesToVectorInOneLogicalTransaction() {
        CompleteAssessmentUseCase useCase = newUseCase(new AssessmentQualityService());

        CompleteAssessmentResult result = runInTransaction(() -> useCase.complete(
                new CompleteAssessmentCommand(versionId, 100, "complete-tx-ok"), authenticated()));

        assertEquals(CompleteAssessmentResult.QualityState.VALID, result.qualityState());
        assertTrue(result.matchingEligible());
        assertTrue(vectors.findCurrentByAccount(accountId).isPresent());
        AffinityVector vector = vectors.findCurrentByAccount(accountId).orElseThrow();
        assertEquals(32, vector.values().length);
        assertEquals(versionId, vector.assessmentVersionId());
        assertEquals(1, events.published.size());
        assertEquals(vector.id(), events.published.getFirst().vectorId());
        assertFalse(progress.findActive(accountId, versionId).isPresent());
        assertEquals("COMPLETED", progress.byId.get(progressId).status());
        assertEquals(100, responses.findByProgress(progressId).size());
    }

    @Test
    void rollsBackWhenVectorCalculationFails() {
        AtomicBoolean calculateCalled = new AtomicBoolean(false);
        AssessmentQualityService failing = new AssessmentQualityService() {
            @Override
            public float[] calculateVectorValues(
                    List<AssessmentItem> catalogue,
                    List<AssessmentResponse> answers,
                    Map<UUID, List<ItemWeight>> weightsByItem) {
                calculateCalled.set(true);
                throw new IllegalStateException("vector calculation failed");
            }
        };
        CompleteAssessmentUseCase useCase = newUseCase(failing);

        assertEquals("IN_PROGRESS", progress.byId.get(progressId).status());
        assertTrue(vectors.current.isEmpty());
        assertTrue(events.published.isEmpty());

        RuntimeException failure = assertThrows(
                RuntimeException.class,
                () -> runInTransaction(() -> useCase.complete(
                        new CompleteAssessmentCommand(versionId, 100, "complete-tx-fail"), authenticated())));
        assertTrue(failure.getMessage().contains("vector calculation failed")
                || (failure.getCause() != null
                        && failure.getCause().getMessage() != null
                        && failure.getCause().getMessage().contains("vector calculation failed")));
        assertTrue(calculateCalled.get());

        // Transactional unit of work restored all mutable side-effect stores.
        assertEquals("IN_PROGRESS", progress.byId.get(progressId).status());
        assertTrue(progress.findActive(accountId, versionId).isPresent());
        assertTrue(vectors.current.isEmpty());
        assertTrue(events.published.isEmpty());
        assertEquals(100, responses.findByProgress(progressId).size());
    }

    @Test
    void rollsBackWhenVectorPersistenceFailsAfterCalculation() {
        CompleteAssessmentUseCase useCase = new CompleteAssessmentUseCase(
                versions,
                items,
                progress,
                responses,
                pairs,
                weights,
                new FailingVectors(vectors),
                new AssessmentQualityService(),
                events,
                CLOCK);

        assertThrows(
                IllegalStateException.class,
                () -> runInTransaction(() -> useCase.complete(
                        new CompleteAssessmentCommand(versionId, 100, "complete-tx-persist-fail"),
                        authenticated())));

        assertEquals("IN_PROGRESS", progress.byId.get(progressId).status());
        assertTrue(vectors.current.isEmpty());
        assertTrue(events.published.isEmpty());
    }

    @Test
    void doesNotPartialCommitOnIncompleteResponseSet() {
        responses.byProgress.get(progressId).removeFirst();
        CompleteAssessmentUseCase useCase = newUseCase(new AssessmentQualityService());

        assertThrows(
                StateConflictException.class,
                () -> runInTransaction(() -> useCase.complete(
                        new CompleteAssessmentCommand(versionId, 100, "complete-tx-incomplete"),
                        authenticated())));

        assertEquals("IN_PROGRESS", progress.byId.get(progressId).status());
        assertTrue(vectors.current.isEmpty());
        assertTrue(events.published.isEmpty());
    }

    /**
     * Lightweight transactional boundary for in-memory repositories: commit on success, restore
     * snapshot on failure (mirrors Spring {@code @Transactional} rollback semantics for this test).
     */
    private <T> T runInTransaction(Supplier<T> work) {
        Snapshot snap = Snapshot.capture(progress, vectors, events);
        try {
            return work.get();
        } catch (RuntimeException ex) {
            snap.restore(progress, vectors, events);
            throw ex;
        }
    }

    private CompleteAssessmentUseCase newUseCase(AssessmentQualityService quality) {
        return new CompleteAssessmentUseCase(
                versions, items, progress, responses, pairs, weights, vectors, quality, events, CLOCK);
    }

    private ActorContext authenticated() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    private void seedHundredAnsweredAssessment() {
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
                    i % 2 == 0 ? AssessmentResponse.ANSWER_NEGATIVE : AssessmentResponse.ANSWER_POSITIVE,
                    UUID.randomUUID(),
                    NOW.minusSeconds(50)));
        }
    }

    private static AssessmentItem item(UUID versionId, int ordinal) {
        List<BigDecimal> w = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            w.add(BigDecimal.ZERO);
        }
        return AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        UUID.randomUUID(),
                        versionId,
                        "item." + ordinal,
                        ordinal,
                        false,
                        BigDecimal.ONE,
                        "DRAFT"),
                w);
    }

    private record Snapshot(
            Map<UUID, AssessmentProgress> progressRows,
            Map<UUID, AffinityVector> vectorsByAccount,
            List<AssessmentCompletedEvent> events) {
        static Snapshot capture(InMemoryProgress progress, InMemoryVectors vectors, RecordingEvents events) {
            return new Snapshot(
                    new HashMap<>(progress.byId),
                    new HashMap<>(vectors.current),
                    new ArrayList<>(events.published));
        }

        void restore(InMemoryProgress progress, InMemoryVectors vectors, RecordingEvents events) {
            progress.byId.clear();
            progress.byId.putAll(progressRows);
            vectors.current.clear();
            vectors.current.putAll(vectorsByAccount);
            events.published.clear();
            events.published.addAll(this.events);
        }
    }

    /** Delegates reads to backing store but fails on create to force mid-transaction abort. */
    static final class FailingVectors implements AffinityVectorRepository {
        private final InMemoryVectors backing;

        FailingVectors(InMemoryVectors backing) {
            this.backing = backing;
        }

        @Override
        public AffinityVector create(AffinityVector vector) {
            throw new IllegalStateException("vector persistence failed");
        }

        @Override
        public Optional<AffinityVector> findCurrentByAccount(UUID accountId) {
            return backing.findCurrentByAccount(accountId);
        }

        @Override
        public Optional<AffinityVector> findById(UUID id) {
            return backing.findById(id);
        }

        @Override
        public List<AffinityVector> findCurrentMatchingEnabled() {
            return backing.findCurrentMatchingEnabled();
        }

        @Override
        public boolean supersedeCurrent(UUID id, UUID accountId, Instant supersededAt) {
            return backing.supersedeCurrent(id, accountId, supersededAt);
        }

        @Override
        public boolean updateMatchingEnabled(UUID accountId, boolean matchingEnabled) {
            return backing.updateMatchingEnabled(accountId, matchingEnabled);
        }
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
            return byId.values().stream().filter(v -> "ACTIVE".equals(v.lifecycle())).toList();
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
            byProgress.computeIfAbsent(response.progressId(), k -> new ArrayList<>()).add(response);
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
            byItem.computeIfAbsent(weight.assessmentItemId(), k -> new ArrayList<>()).add(weight);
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
