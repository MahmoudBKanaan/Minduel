package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.MatchingUseService.MatchingUseState;
import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVectorRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class MatchingUseServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-29T11:00:00Z");

    private InMemoryVectors vectors;
    private MatchingUseService service;
    private UUID accountId;
    private UUID vectorId;

    @BeforeEach
    void setUp() {
        vectors = new InMemoryVectors();
        service = new MatchingUseService(vectors);
        accountId = UUID.randomUUID();
        vectorId = UUID.randomUUID();
        vectors.create(vector(vectorId, accountId, true));
    }

    @Test
    void enablesAndDisablesMatchingIndependentlyOfVectorIdentity() {
        MatchingUseState disabled = service.disable(accountId);
        assertEquals(vectorId, disabled.vectorId());
        assertFalse(disabled.matchingEnabled());
        assertTrue(disabled.hasCurrentVector());
        assertFalse(service.isEligibleForMatching(accountId));

        // Vector still present with same id and immutable values.
        AffinityVector stillThere = vectors.findCurrentByAccount(accountId).orElseThrow();
        assertEquals(vectorId, stillThere.id());
        assertFalse(stillThere.matchingEnabled());
        assertEquals(32, stillThere.values().length);

        MatchingUseState enabled = service.enable(accountId);
        assertTrue(enabled.matchingEnabled());
        assertTrue(service.isEligibleForMatching(accountId));
        assertEquals(
                vectorId, vectors.findCurrentByAccount(accountId).orElseThrow().id());
    }

    @Test
    void setMatchingUseDoesNotDeleteOrSupersedeVector() {
        service.setMatchingUse(accountId, false);
        service.setMatchingUse(accountId, true);
        assertEquals(1, vectors.byId.size());
        AffinityVector current = vectors.findCurrentByAccount(accountId).orElseThrow();
        assertNull(current.supersededAt());
        assertTrue(current.matchingEnabled());
    }

    @Test
    void getMatchingUseWhenNoCurrentVector() {
        UUID other = UUID.randomUUID();
        MatchingUseState state = service.getMatchingUse(other);
        assertFalse(state.hasCurrentVector());
        assertFalse(state.matchingEnabled());
        assertEquals(other, state.accountId());
    }

    @Test
    void rejectsMatchingToggleWithoutCurrentVector() {
        assertThrows(ObjectForbiddenException.class, () -> service.enable(UUID.randomUUID()));
    }

    @Test
    void matchingUseIsIndependentOfSupersededHistoricalRows() {
        AffinityVector historical = vectors.findCurrentByAccount(accountId).orElseThrow();
        vectors.supersedeCurrent(historical.id(), accountId, NOW.plusSeconds(1));
        UUID newId = UUID.randomUUID();
        vectors.create(vector(newId, accountId, false));

        assertFalse(service.getMatchingUse(accountId).matchingEnabled());
        service.enable(accountId);
        assertTrue(service.getMatchingUse(accountId).matchingEnabled());
        // Historical row unchanged (still addressable, not rewritten for matching toggle of current).
        AffinityVector prior = vectors.findById(historical.id()).orElseThrow();
        assertNotNull(prior.supersededAt());
        assertFalse(prior.matchingEnabled());
        assertEquals(newId, service.getMatchingUse(accountId).vectorId());
    }

    private static AffinityVector vector(UUID id, UUID accountId, boolean matchingEnabled) {
        float[] values = new float[32];
        BigDecimal[] confidence = new BigDecimal[32];
        for (int i = 0; i < 32; i++) {
            confidence[i] = BigDecimal.ONE;
        }
        return new AffinityVector(
                id,
                accountId,
                UUID.randomUUID(),
                "v1-1.0.0",
                "affinity-v1",
                values,
                confidence,
                Map.of(),
                matchingEnabled,
                NOW,
                null);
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
            return current.values().stream()
                    .filter(AffinityVector::matchingEnabled)
                    .toList();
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
}
