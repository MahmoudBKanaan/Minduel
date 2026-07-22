package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.domain.AssessmentItem;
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

final class SaveAssessmentResponseUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cd0");
    private static final Instant NOW = Instant.parse("2026-07-25T15:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "f".repeat(64);

    private InMemoryVersions versions;
    private InMemoryItems items;
    private InMemoryProgress progress;
    private InMemoryResponses responses;
    private SaveAssessmentResponseUseCase useCase;
    private UUID accountId;
    private UUID versionId;
    private UUID itemId;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        items = new InMemoryItems();
        progress = new InMemoryProgress();
        responses = new InMemoryResponses();
        useCase = new SaveAssessmentResponseUseCase(versions, items, progress, responses, CLOCK);
        accountId = UUID.randomUUID();
        versionId = UUID.randomUUID();
        versions.create(new AssessmentVersion(
                versionId,
                "3.1.0",
                "ACTIVE",
                100,
                "affinity-v1",
                HASH,
                UUID.randomUUID(),
                NOW.minusSeconds(5),
                NOW.minusSeconds(50)));
        AssessmentItem item = activeItem(versionId, 3);
        itemId = item.id();
        items.create(item);
    }

    @Test
    void requiresAuthenticatedOwner() {
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(AuthenticationFailureException.class, () -> useCase.save(validCommand(), actor));
    }

    @Test
    void rejectsNonBinaryAnswer() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new SaveAssessmentResponseCommand(
                        UUID.randomUUID(), UUID.randomUUID(), 0, 0, "save-response-key-01"));
    }

    @Test
    void upsertsAnswerAndAdvancesProgressWithRevision() {
        SaveAssessmentResponseResult result = useCase.save(validCommand(), authenticatedActor());
        assertEquals(itemId, result.itemId());
        assertEquals(1, result.answer());
        assertTrue(result.serverRevision() >= 1);
        assertEquals(1, result.progress().answeredItems());
        assertEquals(1, responses.byKey.size());
        assertEquals(3, progress.byId.values().iterator().next().lastOrdinal());
    }

    @Test
    void idempotentReplayReturnsSameOutcome() {
        SaveAssessmentResponseCommand command = validCommand();
        SaveAssessmentResponseResult first = useCase.save(command, authenticatedActor());
        SaveAssessmentResponseResult second = useCase.save(command, authenticatedActor());
        assertEquals(first.itemId(), second.itemId());
        assertEquals(first.answer(), second.answer());
        assertEquals(1, responses.byKey.size());
    }

    @Test
    void rejectsUnknownItemOrInactiveVersion() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(
                        new SaveAssessmentResponseCommand(
                                UUID.randomUUID(),
                                versionId,
                                1,
                                1,
                                "save-response-key-unknown"),
                        authenticatedActor()));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(
                        new SaveAssessmentResponseCommand(
                                itemId, UUID.randomUUID(), 1, 1, "save-response-key-badver"),
                        authenticatedActor()));
    }

    @Test
    void replacesExistingAnswerBeforeCompletion() {
        useCase.save(validCommand(), authenticatedActor());
        SaveAssessmentResponseResult flipped = useCase.save(
                new SaveAssessmentResponseCommand(itemId, versionId, -1, 2, "save-response-key-flip"),
                authenticatedActor());
        assertEquals(-1, flipped.answer());
        assertEquals(1, responses.byKey.size());
        assertEquals((short) -1, responses.byKey.values().iterator().next().answer());
    }

    private SaveAssessmentResponseCommand validCommand() {
        return new SaveAssessmentResponseCommand(itemId, versionId, 1, 1, "save-response-key-01");
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    private static AssessmentItem activeItem(UUID versionId, int ordinal) {
        List<BigDecimal> weights = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            weights.add(BigDecimal.ZERO);
        }
        UUID id = UUID.randomUUID();
        return AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        id, versionId, "item." + ordinal, ordinal, false, new BigDecimal("0.8"), "DRAFT"),
                weights);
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
            AssessmentProgress next = current.advance(expectedServerRevision, clientRevision, lastOrdinal, updatedAt);
            byId.put(id, next);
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
