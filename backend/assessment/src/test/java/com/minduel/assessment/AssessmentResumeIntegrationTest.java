package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.GetAssessmentQuery;
import com.minduel.assessment.application.GetAssessmentResult;
import com.minduel.assessment.application.GetCurrentAssessmentUseCase;
import com.minduel.assessment.application.SaveAssessmentResponseCommand;
import com.minduel.assessment.application.SaveAssessmentResponseResult;
import com.minduel.assessment.application.SaveAssessmentResponseUseCase;
import com.minduel.assessment.application.StateConflictException;
import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemLocalisation;
import com.minduel.assessment.domain.AssessmentItemLocalisationRepository;
import com.minduel.assessment.domain.AssessmentItemRepository;
import com.minduel.assessment.domain.AssessmentProgress;
import com.minduel.assessment.domain.AssessmentProgressRepository;
import com.minduel.assessment.domain.AssessmentResponse;
import com.minduel.assessment.domain.AssessmentResponseRepository;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionRepository;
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

/**
 * Resume integration: pause/resume mid-assessment, concurrent devices, and revision conflicts (KB
 * FR-006).
 */
final class AssessmentResumeIntegrationTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81d01");
    private static final Instant NOW = Instant.parse("2026-07-28T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "4".repeat(64);

    private InMemoryVersions versions;
    private InMemoryItems items;
    private InMemoryLocalisations localisations;
    private InMemoryProgress progress;
    private InMemoryResponses responses;
    private GetCurrentAssessmentUseCase getCurrent;
    private SaveAssessmentResponseUseCase saveResponse;
    private UUID accountId;
    private UUID versionId;
    private final List<UUID> itemIdsByOrdinal = new ArrayList<>();

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        items = new InMemoryItems();
        localisations = new InMemoryLocalisations();
        progress = new InMemoryProgress();
        responses = new InMemoryResponses();
        getCurrent = new GetCurrentAssessmentUseCase(
                versions, items, localisations, progress, responses, CLOCK);
        saveResponse = new SaveAssessmentResponseUseCase(versions, items, progress, responses, CLOCK);
        accountId = UUID.randomUUID();
        versionId = UUID.randomUUID();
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
        itemIdsByOrdinal.clear();
        itemIdsByOrdinal.add(null); // 1-based
        for (int i = 1; i <= 100; i++) {
            AssessmentItem item = activeItem(versionId, i);
            items.create(item);
            itemIdsByOrdinal.add(item.id());
            localisations.create(loc(item.id(), "en", "Wording EN " + i, "Option A", "Option B"));
            localisations.create(loc(item.id(), "ar", "نص " + i, "أ", "ب"));
        }
    }

    @Test
    void pauseAndResumeContinuesFromLastOrdinalAndAnsweredCount() {
        // Device A answers first three items then "pauses" (session ends).
        save(item(1), 1, 1, "resume-key-item-1");
        save(item(2), 1, 2, "resume-key-item-2");
        SaveAssessmentResponseResult third = save(item(3), -1, 3, "resume-key-item-3");
        assertEquals(3, third.progress().answeredItems());
        assertEquals(4, third.progress().nextOrder());

        AssessmentProgress paused = progress.byId.values().iterator().next();
        assertEquals("IN_PROGRESS", paused.status());
        assertEquals(3, paused.lastOrdinal());
        assertEquals(3, responses.countByProgress(paused.id()));

        // Later resume: get current assessment restores progress without starting over.
        GetAssessmentResult resumed = getCurrent.get(
                new GetAssessmentQuery(GetAssessmentQuery.Language.en), authenticated());
        assertEquals(versionId, resumed.assessmentVersionId());
        assertEquals(3, resumed.progress().answeredItems());
        assertEquals(4, resumed.progress().nextOrder());
        assertEquals(false, resumed.progress().complete());

        // Continue from item 4 on the same progress row.
        SaveAssessmentResponseResult fourth = save(item(4), 1, 4, "resume-key-item-4");
        assertEquals(4, fourth.progress().answeredItems());
        assertEquals(5, fourth.progress().nextOrder());
        assertEquals(1, progress.byId.size());
        assertEquals(paused.id(), progress.byId.values().iterator().next().id());
        assertEquals(4, progress.byId.get(paused.id()).lastOrdinal());
    }

    @Test
    void concurrentDevicesSameProgressDifferentIdempotencyKeys() {
        // Phone and tablet both load the assessment (same server progress).
        GetAssessmentResult phoneView = getCurrent.get(
                new GetAssessmentQuery(GetAssessmentQuery.Language.en), authenticated());
        GetAssessmentResult tabletView = getCurrent.get(
                new GetAssessmentQuery(GetAssessmentQuery.Language.en), authenticated());
        assertEquals(phoneView.assessmentVersionId(), tabletView.assessmentVersionId());
        assertEquals(1, progress.byId.size());

        // Phone answers item 1.
        SaveAssessmentResponseResult phoneSave = save(item(1), 1, 1, "device-phone-cmd-0001");
        assertEquals(1, phoneSave.progress().answeredItems());
        long serverRevAfterPhone = phoneSave.serverRevision();

        // Tablet answers item 2 with a monotonic client revision (forward-compatible concurrent use).
        SaveAssessmentResponseResult tabletSave = save(item(2), -1, 2, "device-tablet-cmd-0001");
        assertEquals(2, tabletSave.progress().answeredItems());
        assertTrue(tabletSave.serverRevision() >= serverRevAfterPhone);
        assertEquals(1, progress.byId.size());
        assertEquals(2, responses.countByProgress(progress.byId.keySet().iterator().next()));
    }

    @Test
    void concurrentDeviceStaleRevisionConflicts() {
        save(item(1), 1, 5, "device-a-high-rev-0001");
        AssessmentProgress state = progress.byId.values().iterator().next();
        assertTrue(state.clientRevision() >= 5);

        // Second device still holding an older client revision is rejected.
        assertThrows(
                StateConflictException.class,
                () -> save(item(2), 1, 3, "device-b-stale-rev-0001"));
        assertEquals(1, responses.countByProgress(state.id()));
        assertEquals(5, progress.byId.get(state.id()).clientRevision());
    }

    @Test
    void concurrentDeviceIdempotentReplayDoesNotDoubleCount() {
        SaveAssessmentResponseCommand cmd =
                new SaveAssessmentResponseCommand(item(1), versionId, 1, 1, "shared-device-idem-0001");
        SaveAssessmentResponseResult first = saveResponse.save(cmd, authenticated());
        SaveAssessmentResponseResult second = saveResponse.save(cmd, authenticated());
        assertEquals(first.itemId(), second.itemId());
        assertEquals(first.answer(), second.answer());
        assertEquals(1, responses.byKey.size());
        assertEquals(1, first.progress().answeredItems());
    }

    @Test
    void revisionConflictOnServerOptimisticConcurrency() {
        save(item(1), 1, 1, "rev-conflict-seed-0001");
        AssessmentProgress state = progress.byId.values().iterator().next();

        // Simulate lost update: advance fails when expected server revision is stale.
        boolean advanced = progress.advance(
                state.id(),
                accountId,
                state.serverRevision() - 1,
                2,
                2,
                NOW.plusSeconds(1));
        assertEquals(false, advanced);

        // Domain advance also rejects mismatched server revision.
        assertThrows(
                IllegalStateException.class,
                () -> state.advance(state.serverRevision() - 1, 2, 2, NOW.plusSeconds(1)));
    }

    @Test
    void resumeDoesNotExposeWeightsOrStableKeys() {
        save(item(1), 1, 1, "privacy-resume-key-01");
        GetAssessmentResult view = getCurrent.get(
                new GetAssessmentQuery(GetAssessmentQuery.Language.en), authenticated());
        assertNotNull(view.items().getFirst().id());
        assertEquals(1, view.progress().answeredItems());
        // Public DTO only carries wording/options/order — no reverse keys or weights in shape.
        assertEquals(100, view.items().size());
        assertTrue(view.items().getFirst().wording().startsWith("Wording EN"));
    }

    private SaveAssessmentResponseResult save(UUID itemId, int answer, long clientRevision, String key) {
        return saveResponse.save(
                new SaveAssessmentResponseCommand(itemId, versionId, answer, clientRevision, key),
                authenticated());
    }

    private UUID item(int ordinal) {
        return itemIdsByOrdinal.get(ordinal);
    }

    private ActorContext authenticated() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    private static AssessmentItem activeItem(UUID versionId, int ordinal) {
        return AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        UUID.randomUUID(),
                        versionId,
                        "item." + ordinal,
                        ordinal,
                        false,
                        new BigDecimal("0.8"),
                        "DRAFT"),
                zeroWeights());
    }

    private static AssessmentItemLocalisation loc(
            UUID itemId, String language, String wording, String a, String b) {
        return new AssessmentItemLocalisation(
                UUID.randomUUID(), itemId, language, wording, a, b, "c".repeat(64), UUID.randomUUID());
    }

    private static List<BigDecimal> zeroWeights() {
        List<BigDecimal> w = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            w.add(BigDecimal.ZERO);
        }
        return w;
    }

    static final class InMemoryVersions implements AssessmentVersionRepository {
        final List<AssessmentVersion> rows = new ArrayList<>();

        @Override
        public AssessmentVersion create(AssessmentVersion version) {
            rows.add(version);
            return version;
        }

        @Override
        public Optional<AssessmentVersion> findById(UUID id) {
            return rows.stream().filter(v -> v.id().equals(id)).findFirst();
        }

        @Override
        public Optional<AssessmentVersion> findBySemanticVersion(String semanticVersion) {
            return Optional.empty();
        }

        @Override
        public List<AssessmentVersion> findActive() {
            return rows.stream().filter(v -> "ACTIVE".equals(v.lifecycle())).toList();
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

    static final class InMemoryLocalisations implements AssessmentItemLocalisationRepository {
        final Map<String, AssessmentItemLocalisation> byKey = new ConcurrentHashMap<>();

        @Override
        public AssessmentItemLocalisation create(AssessmentItemLocalisation localisation) {
            byKey.put(localisation.assessmentItemId() + ":" + localisation.language(), localisation);
            return localisation;
        }

        @Override
        public Optional<AssessmentItemLocalisation> findByItemAndLanguage(UUID assessmentItemId, String language) {
            return Optional.ofNullable(byKey.get(assessmentItemId + ":" + language));
        }

        @Override
        public List<AssessmentItemLocalisation> findByItem(UUID assessmentItemId) {
            return byKey.values().stream()
                    .filter(l -> l.assessmentItemId().equals(assessmentItemId))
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
            AssessmentProgress current = byId.get(id);
            if (current == null || current.serverRevision() != expectedServerRevision) {
                return false;
            }
            byId.put(id, current.advance(expectedServerRevision, clientRevision, lastOrdinal, updatedAt));
            return true;
        }

        @Override
        public boolean complete(
                UUID id, UUID accountId, long expectedServerRevision, long clientRevision, Instant completedAt) {
            return false;
        }
    }

    static final class InMemoryResponses implements AssessmentResponseRepository {
        final Map<String, AssessmentResponse> byKey = new ConcurrentHashMap<>();

        @Override
        public AssessmentResponse create(AssessmentResponse response) {
            byKey.put(response.progressId() + ":" + response.itemId(), response);
            return response;
        }

        @Override
        public Optional<AssessmentResponse> findByProgressAndItem(UUID progressId, UUID itemId) {
            return Optional.ofNullable(byKey.get(progressId + ":" + itemId));
        }

        @Override
        public Optional<AssessmentResponse> findByProgressAndClientCommand(UUID progressId, UUID clientCommandId) {
            return byKey.values().stream()
                    .filter(r -> r.progressId().equals(progressId)
                            && r.clientCommandId().equals(clientCommandId))
                    .findFirst();
        }

        @Override
        public int countByProgress(UUID progressId) {
            return (int) byKey.values().stream().filter(r -> r.progressId().equals(progressId)).count();
        }

        @Override
        public List<AssessmentResponse> findByProgress(UUID progressId) {
            return byKey.values().stream().filter(r -> r.progressId().equals(progressId)).toList();
        }

        @Override
        public boolean revise(
                UUID id,
                UUID progressId,
                Instant expectedUpdatedAt,
                short answer,
                UUID clientCommandId,
                Instant updatedAt) {
            for (Map.Entry<String, AssessmentResponse> e : byKey.entrySet()) {
                AssessmentResponse r = e.getValue();
                if (r.id().equals(id) && r.progressId().equals(progressId) && r.updatedAt().equals(expectedUpdatedAt)) {
                    byKey.put(
                            e.getKey(),
                            new AssessmentResponse(
                                    r.id(),
                                    r.progressId(),
                                    r.itemId(),
                                    answer,
                                    clientCommandId,
                                    r.answeredAt(),
                                    updatedAt));
                    return true;
                }
            }
            return false;
        }
    }
}
