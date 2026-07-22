package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.VectorVersionService.PublishCommand;
import com.minduel.assessment.application.VectorVersionService.PublishResult;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.AffinityVectorRepository;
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

final class VectorVersionServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-29T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryVectors vectors;
    private VectorVersionService service;
    private UUID accountId;
    private UUID assessmentVersionId;

    @BeforeEach
    void setUp() {
        vectors = new InMemoryVectors();
        service = new VectorVersionService(vectors, CLOCK);
        accountId = UUID.randomUUID();
        assessmentVersionId = UUID.randomUUID();
    }

    @Test
    void publishesFirstImmutableVectorAsCurrent() {
        PublishResult result = service.publish(command(AffinityVector32.zeros(), true));
        assertFalse(result.supersededPrior());
        assertTrue(result.supersededVectorId().isEmpty());
        assertNull(result.current().supersededAt());
        assertEquals(accountId, result.current().accountId());
        assertEquals(assessmentVersionId, result.current().assessmentVersionId());
        assertEquals(NOW, result.current().createdAt());
        assertEquals(1, vectors.byId.size());
        assertTrue(service.findCurrent(accountId).isPresent());
    }

    @Test
    void supersedesPriorCurrentWithoutRewritingHistoricalValues() {
        AffinityVector32 firstValues = vectorWith(0, "0.500000");
        PublishResult first = service.publish(command(firstValues, true));
        UUID historicalId = first.current().id();
        float[] historicalSnapshot = first.current().values();

        AffinityVector32 secondValues = vectorWith(0, "-0.250000");
        PublishResult second = service.publish(command(secondValues, false));

        assertTrue(second.supersededPrior());
        assertEquals(historicalId, second.supersededVectorId().orElseThrow());
        assertNotEquals(historicalId, second.current().id());
        assertNull(second.current().supersededAt());
        assertFalse(second.current().matchingEnabled());

        AffinityVector historical = service.findById(historicalId).orElseThrow();
        assertNotNull(historical.supersededAt());
        assertEquals(NOW, historical.supersededAt());
        assertArrayEquals(historicalSnapshot, historical.values());
        assertEquals(
                0,
                new BigDecimal("0.500000")
                        .compareTo(BigDecimal.valueOf(historical.values()[0])
                                .setScale(6, java.math.RoundingMode.HALF_UP)));
        // Historical row still addressable; only one current.
        assertEquals(
                second.current().id(),
                service.findCurrent(accountId).orElseThrow().id());
        assertEquals(2, vectors.byId.size());
    }

    @Test
    void historicalReferenceRemainsLoadableAfterMultipleSupersessions() {
        UUID v1 = service.publish(command(vectorWith(1, "0.100000"), true))
                .current()
                .id();
        UUID v2 = service.publish(command(vectorWith(1, "0.200000"), true))
                .current()
                .id();
        UUID v3 = service.publish(command(vectorWith(1, "0.300000"), true))
                .current()
                .id();

        assertTrue(service.findById(v1).orElseThrow().supersededAt() != null);
        assertTrue(service.findById(v2).orElseThrow().supersededAt() != null);
        assertNull(service.findById(v3).orElseThrow().supersededAt());
        assertEquals(v3, service.findCurrent(accountId).orElseThrow().id());
        assertArrayEquals(
                vectorWith(1, "0.100000").toFloatArray(),
                service.findById(v1).orElseThrow().values(),
                1e-5f);
    }

    private PublishCommand command(AffinityVector32 values, boolean matchingEnabled) {
        return new PublishCommand(
                accountId,
                assessmentVersionId,
                "v1-1.0.0",
                "affinity-v1",
                values,
                AffinityConfidence32.ones(),
                Map.of("source", "test"),
                matchingEnabled);
    }

    private static AffinityVector32 vectorWith(int index, String value) {
        List<BigDecimal> values = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            values.add(BigDecimal.ZERO);
        }
        values.set(index, new BigDecimal(value));
        return AffinityVector32.of(values);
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
            if (existing == null || !existing.accountId().equals(accountId) || existing.supersededAt() != null) {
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
            if (current.get(accountId) != null && current.get(accountId).id().equals(id)) {
                current.remove(accountId);
            }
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
