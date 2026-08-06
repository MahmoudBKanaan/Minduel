package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.ActorContext;
import com.minduel.assessment.application.AuthenticationFailureException;
import com.minduel.assessment.application.ObjectForbiddenException;
import com.minduel.assessment.application.SaveAssessmentResponseCommand;
import com.minduel.assessment.application.SaveAssessmentResponseResult;
import com.minduel.assessment.application.SaveAssessmentResponseUseCase;
import com.minduel.assessment.application.StateConflictException;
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

/**
 * Save-assessment-response cases: version, item, answer, revision, duplicate and completed-state
 * (KB FR-006).
 */
final class SaveAssessmentResponseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cf0");
    private static final Instant NOW = Instant.parse("2026-07-27T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "e".repeat(64);

    private InMemoryVersions versions;
    private InMemoryItems items;
    private InMemoryProgress progress;
    private InMemoryResponses responses;
    private SaveAssessmentResponseUseCase useCase;
    private UUID accountId;
    private UUID versionId;
    private UUID itemId;
    private UUID secondItemId;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        items = new InMemoryItems();
        progress = new InMemoryProgress();
        responses = new InMemoryResponses();
        useCase = new SaveAssessmentResponseUseCase(versions, items, progress, responses, CLOCK);
        accountId = UUID.randomUUID();
        versionId = UUID.randomUUID();
        versions.create(activeVersion(versionId, "4.0.0"));
        AssessmentItem first = activeItem(versionId, 1);
        AssessmentItem second = activeItem(versionId, 2);
        itemId = first.id();
        secondItemId = second.id();
        items.create(first);
        items.create(second);
    }

    @Test
    void requiresAuthenticatedActor() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.save(
                        command(itemId, versionId, 1, 1, "save-response-key-auth"),
                        new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1")));
    }

    @Test
    void rejectsInactiveOrUnknownVersion() {
        UUID draftId = UUID.randomUUID();
        versions.create(AssessmentVersion.draft(draftId, "4.0.1-draft", 100, "affinity-v1", HASH, NOW));
        AssessmentItem draftItem = activeItem(draftId, 1);
        items.create(draftItem);

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(
                        command(draftItem.id(), draftId, 1, 1, "save-response-key-draft-ver"), authenticated()));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(
                        command(itemId, UUID.randomUUID(), 1, 1, "save-response-key-unknown-ver"), authenticated()));
    }

    @Test
    void rejectsUnknownOrInactiveItem() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(
                        command(UUID.randomUUID(), versionId, 1, 1, "save-response-key-unknown-item"),
                        authenticated()));

        UUID retiredId = UUID.randomUUID();
        List<BigDecimal> weights = zeroWeights();
        AssessmentItem retired = AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        retiredId, versionId, "item.retired", 3, false, new BigDecimal("0.5"), "RETIRED"),
                weights);
        items.byId.put(retiredId, retired);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(
                        command(retiredId, versionId, 1, 1, "save-response-key-retired-item"), authenticated()));
    }

    @Test
    void rejectsNonBinaryAnswerAtCommandConstruction() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new SaveAssessmentResponseCommand(itemId, versionId, 0, 1, "save-response-key-zero"));
        assertThrows(
                IllegalArgumentException.class,
                () -> new SaveAssessmentResponseCommand(itemId, versionId, 2, 1, "save-response-key-two"));
    }

    @Test
    void acceptsPositiveAndNegativeBinaryAnswers() {
        SaveAssessmentResponseResult positive =
                useCase.save(command(itemId, versionId, 1, 1, "save-response-key-pos"), authenticated());
        assertEquals(1, positive.answer());
        assertEquals(1, positive.progress().answeredItems());

        SaveAssessmentResponseResult negative =
                useCase.save(command(secondItemId, versionId, -1, 2, "save-response-key-neg"), authenticated());
        assertEquals(-1, negative.answer());
        assertEquals(2, negative.progress().answeredItems());
    }

    @Test
    void rejectsStaleClientRevision() {
        useCase.save(command(itemId, versionId, 1, 5, "save-response-key-rev-high"), authenticated());
        assertThrows(
                StateConflictException.class,
                () -> useCase.save(
                        command(secondItemId, versionId, 1, 3, "save-response-key-rev-stale"), authenticated()));
    }

    @Test
    void advancesServerRevisionAndLastOrdinal() {
        SaveAssessmentResponseResult first =
                useCase.save(command(itemId, versionId, 1, 1, "save-response-key-adv-1"), authenticated());
        assertTrue(first.serverRevision() >= 1);
        AssessmentProgress state = progress.byId.values().iterator().next();
        assertEquals(1, state.lastOrdinal());

        SaveAssessmentResponseResult second =
                useCase.save(command(secondItemId, versionId, -1, 2, "save-response-key-adv-2"), authenticated());
        assertTrue(second.serverRevision() >= first.serverRevision());
        assertEquals(2, progress.byId.get(state.id()).lastOrdinal());
    }

    @Test
    void duplicateIdempotentKeyReplaysSameOutcomeWithoutSecondInsert() {
        SaveAssessmentResponseCommand cmd = command(itemId, versionId, 1, 1, "save-response-key-dup");
        SaveAssessmentResponseResult a = useCase.save(cmd, authenticated());
        SaveAssessmentResponseResult b = useCase.save(cmd, authenticated());
        assertEquals(a.itemId(), b.itemId());
        assertEquals(a.answer(), b.answer());
        assertEquals(1, responses.byKey.size());
    }

    @Test
    void duplicateIdempotentKeyWithDifferentPayloadConflicts() {
        useCase.save(command(itemId, versionId, 1, 1, "save-response-key-conflict"), authenticated());
        assertThrows(
                StateConflictException.class,
                () -> useCase.save(command(itemId, versionId, -1, 1, "save-response-key-conflict"), authenticated()));
    }

    @Test
    void revisesExistingAnswerBeforeCompletion() {
        useCase.save(command(itemId, versionId, 1, 1, "save-response-key-orig"), authenticated());
        SaveAssessmentResponseResult revised =
                useCase.save(command(itemId, versionId, -1, 2, "save-response-key-revise"), authenticated());
        assertEquals(-1, revised.answer());
        assertEquals(1, responses.byKey.size());
        assertEquals((short) -1, responses.byKey.values().iterator().next().answer());
    }

    @Test
    void rejectsSaveWhenProgressCompleted() {
        // Seed a terminal attempt and surface it as the current progress (not only IN_PROGRESS).
        AssessmentProgress completed = new AssessmentProgress(
                UUID.randomUUID(),
                accountId,
                versionId,
                "COMPLETED",
                100,
                100,
                100,
                NOW.minusSeconds(1000),
                NOW.minusSeconds(10),
                NOW.minusSeconds(10));
        progress.byId.put(completed.id(), completed);
        progress.surfaceTerminalAttempts = true;

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(command(itemId, versionId, 1, 101, "save-response-key-completed"), authenticated()));
        assertTrue(responses.byKey.isEmpty());
    }

    @Test
    void rejectsSaveWhenProgressInvalidated() {
        AssessmentProgress invalidated = new AssessmentProgress(
                UUID.randomUUID(),
                accountId,
                versionId,
                "INVALIDATED",
                10,
                10,
                10,
                NOW.minusSeconds(1000),
                NOW.minusSeconds(5),
                null);
        progress.byId.put(invalidated.id(), invalidated);
        progress.surfaceTerminalAttempts = true;

        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.save(
                        command(itemId, versionId, 1, 11, "save-response-key-invalidated"), authenticated()));
        assertTrue(responses.byKey.isEmpty());
    }

    @Test
    void domainRejectsAnswerRevisionAfterCompletion() {
        AssessmentProgress completed = new AssessmentProgress(
                UUID.randomUUID(),
                accountId,
                versionId,
                "COMPLETED",
                100,
                100,
                100,
                NOW.minusSeconds(1000),
                NOW.minusSeconds(10),
                NOW.minusSeconds(10));
        AssessmentResponse existing = AssessmentResponse.capture(
                UUID.randomUUID(),
                completed.id(),
                itemId,
                AssessmentResponse.ANSWER_POSITIVE,
                UUID.randomUUID(),
                NOW.minusSeconds(20));
        assertThrows(
                IllegalStateException.class,
                () -> existing.replaceBeforeCompletion(
                        completed, AssessmentResponse.ANSWER_NEGATIVE, UUID.randomUUID(), NOW));
    }

    private SaveAssessmentResponseCommand command(
            UUID item, UUID version, int answer, long clientRevision, String idempotencyKey) {
        return new SaveAssessmentResponseCommand(item, version, answer, clientRevision, idempotencyKey);
    }

    private ActorContext authenticated() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    private static AssessmentVersion activeVersion(UUID id, String semantic) {
        return new AssessmentVersion(
                id,
                semantic,
                "ACTIVE",
                100,
                "affinity-v1",
                HASH,
                UUID.randomUUID(),
                NOW.minusSeconds(5),
                NOW.minusSeconds(50));
    }

    private static AssessmentItem activeItem(UUID versionId, int ordinal) {
        UUID id = UUID.randomUUID();
        return AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        id, versionId, "item." + ordinal, ordinal, false, new BigDecimal("0.8"), "DRAFT"),
                zeroWeights());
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
                    .toList();
        }
    }

    static final class InMemoryProgress implements AssessmentProgressRepository {
        final Map<UUID, AssessmentProgress> byId = new ConcurrentHashMap<>();
        /** When true, returns terminal attempts so completed-state rejection can be exercised. */
        boolean surfaceTerminalAttempts;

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
                            && (surfaceTerminalAttempts || p.isInProgress()))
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
            return (int) byKey.values().stream()
                    .filter(r -> r.progressId().equals(progressId))
                    .count();
        }

        @Override
        public List<AssessmentResponse> findByProgress(UUID progressId) {
            return byKey.values().stream()
                    .filter(r -> r.progressId().equals(progressId))
                    .toList();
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
                if (r.id().equals(id)
                        && r.progressId().equals(progressId)
                        && r.updatedAt().equals(expectedUpdatedAt)) {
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
