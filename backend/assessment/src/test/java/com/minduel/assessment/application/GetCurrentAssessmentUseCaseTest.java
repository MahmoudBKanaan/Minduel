package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class GetCurrentAssessmentUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81cc0");
    private static final Instant NOW = Instant.parse("2026-07-25T14:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "e".repeat(64);

    private InMemoryVersions versions;
    private InMemoryItems items;
    private InMemoryLocalisations localisations;
    private InMemoryProgress progress;
    private InMemoryResponses responses;
    private GetCurrentAssessmentUseCase useCase;
    private UUID accountId;
    private UUID versionId;

    @BeforeEach
    void setUp() {
        versions = new InMemoryVersions();
        items = new InMemoryItems();
        localisations = new InMemoryLocalisations();
        progress = new InMemoryProgress();
        responses = new InMemoryResponses();
        useCase = new GetCurrentAssessmentUseCase(
                versions, items, localisations, progress, responses, CLOCK);
        accountId = UUID.randomUUID();
        versionId = UUID.randomUUID();
        versions.create(new AssessmentVersion(
                versionId,
                "3.0.0",
                "ACTIVE",
                100,
                "affinity-v1",
                HASH,
                UUID.randomUUID(),
                NOW.minusSeconds(10),
                NOW.minusSeconds(100)));
        for (int i = 1; i <= 100; i++) {
            AssessmentItem item = activeItem(versionId, i);
            items.create(item);
            localisations.create(loc(item.id(), "en", "Wording EN " + i, "A EN", "B EN"));
            localisations.create(loc(item.id(), "ar", "نص " + i, "أ", "ب"));
        }
    }

    @Test
    void requiresAuthenticatedOwner() {
        ActorContext actor = new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1");
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.get(new GetAssessmentQuery(GetAssessmentQuery.Language.en), actor));
    }

    @Test
    void returnsActiveWordingOptionsAndProgressInRequestedLanguageOnly() {
        GetAssessmentResult en = useCase.get(
                new GetAssessmentQuery(GetAssessmentQuery.Language.en), authenticatedActor());
        assertEquals(versionId, en.assessmentVersionId());
        assertEquals(100, en.totalItems());
        assertEquals(100, en.items().size());
        assertEquals(0, en.progress().answeredItems());
        assertEquals(1, en.items().getFirst().order());
        assertTrue(en.items().getFirst().wording().startsWith("Wording EN"));
        assertEquals("A EN", en.items().getFirst().optionA());

        GetAssessmentResult ar = useCase.get(
                new GetAssessmentQuery(GetAssessmentQuery.Language.ar), authenticatedActor());
        assertTrue(ar.items().getFirst().wording().startsWith("نص"));
    }

    @Test
    void publicItemShapeNeverIncludesWeightsKeysOrConsistencyMetadata() {
        Set<String> fields = Arrays.stream(GetAssessmentResult.Item.class.getRecordComponents())
                .map(RecordComponent::getName)
                .map(n -> n.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        assertFalse(fields.contains("weight") || fields.contains("weights") || fields.contains("signedweights"));
        assertFalse(fields.contains("reversekey") || fields.contains("stablekey") || fields.contains("stableid"));
        assertFalse(fields.contains("consistency") || fields.contains("quality") || fields.contains("itemquality"));
        assertTrue(fields.containsAll(Set.of("id", "order", "wording", "optiona", "optionb")));
    }

    @Test
    void rejectsWhenCatalogueNotFullyLocalised() {
        UUID item50 = items.byId.values().stream()
                .filter(i -> i.ordinal() == 50)
                .findFirst()
                .orElseThrow()
                .id();
        localisations.byKey.remove(item50 + ":en");
        assertThrows(
                StateConflictException.class,
                () -> useCase.get(new GetAssessmentQuery(GetAssessmentQuery.Language.en), authenticatedActor()));
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "127.0.0.1");
    }

    private static AssessmentItem activeItem(UUID versionId, int ordinal) {
        UUID id = UUID.randomUUID();
        List<BigDecimal> weights = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            weights.add(BigDecimal.ZERO);
        }
        return AssessmentItem.withWeights(
                AssessmentItem.metadata(
                        id, versionId, "item." + ordinal, ordinal, false, new BigDecimal("0.9"), "DRAFT"),
                weights);
    }

    private static AssessmentItemLocalisation loc(
            UUID itemId, String language, String wording, String a, String b) {
        return new AssessmentItemLocalisation(
                UUID.randomUUID(), itemId, language, wording, a, b, HASH, null);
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
            return rows.stream().filter(v -> v.semanticVersion().equals(semanticVersion)).findFirst();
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
            // Store as ACTIVE for catalogue read (weights attached).
            AssessmentItem active = AssessmentItem.withWeights(
                    AssessmentItem.metadata(
                            item.id(),
                            item.assessmentVersionId(),
                            item.stableKey(),
                            item.ordinal(),
                            item.reverseKey(),
                            item.itemQuality(),
                            "ACTIVE"),
                    item.hasFullWeightVector() ? item.signedWeights() : zeroWeights());
            byId.put(active.id(), active);
            return active;
        }

        @Override
        public Optional<AssessmentItem> findByVersionAndStableKey(UUID assessmentVersionId, String stableKey) {
            return byId.values().stream()
                    .filter(i -> i.assessmentVersionId().equals(assessmentVersionId)
                            && i.stableKey().equals(stableKey))
                    .findFirst();
        }

        @Override
        public List<AssessmentItem> findByVersionOrdered(UUID assessmentVersionId) {
            return byId.values().stream()
                    .filter(i -> i.assessmentVersionId().equals(assessmentVersionId))
                    .sorted((a, b) -> Integer.compare(a.ordinal(), b.ordinal()))
                    .toList();
        }

        private static List<BigDecimal> zeroWeights() {
            List<BigDecimal> w = new ArrayList<>(32);
            for (int i = 0; i < 32; i++) {
                w.add(BigDecimal.ZERO);
            }
            return w;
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
            return false;
        }

        @Override
        public boolean complete(
                UUID id, UUID accountId, long expectedServerRevision, long clientRevision, Instant completedAt) {
            return false;
        }
    }

    static final class InMemoryResponses implements AssessmentResponseRepository {
        @Override
        public AssessmentResponse create(AssessmentResponse response) {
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
            return 0;
        }

        @Override
        public List<AssessmentResponse> findByProgress(UUID progressId) {
            return List.of();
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
}
