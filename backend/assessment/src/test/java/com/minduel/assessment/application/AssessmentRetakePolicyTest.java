package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AssessmentRetakePolicy.DenialReason;
import com.minduel.assessment.domain.AffinityVector;
import com.minduel.assessment.domain.AffinityVectorRepository;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.AssessmentVersionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class AssessmentRetakePolicyTest {
    private static final Instant NOW = Instant.parse("2026-07-25T17:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "1".repeat(64);

    private InMemoryVectors vectors;
    private InMemoryVersions versions;
    private AssessmentRetakePolicy policy;
    private UUID accountId;
    private UUID versionV1;
    private UUID versionV2Major;

    @BeforeEach
    void setUp() {
        vectors = new InMemoryVectors();
        versions = new InMemoryVersions();
        policy = new AssessmentRetakePolicy(vectors, versions, CLOCK);
        accountId = UUID.randomUUID();
        versionV1 = UUID.randomUUID();
        versionV2Major = UUID.randomUUID();
        versions.put(version(versionV1, "1.0.0", NOW.minus(Duration.ofDays(100))));
        versions.put(version(versionV2Major, "2.0.0", NOW.minus(Duration.ofDays(1))));
    }

    @Test
    void allowsFirstAssessment() {
        assertTrue(policy.evaluate(accountId, versionV1).allowed());
    }

    @Test
    void enforcesThirtyDayCooldown() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(10))));
        var decision = policy.evaluate(accountId, versionV1);
        assertFalse(decision.allowed());
        assertEquals(DenialReason.COOLDOWN_ACTIVE, decision.reason().orElseThrow());
        assertTrue(decision.cooldownEndsAt().isPresent());
        assertThrows(ObjectForbiddenException.class, () -> policy.requireAllowed(accountId, versionV1, false));
    }

    @Test
    void allowsAfterCooldownExpires() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(31))));
        assertTrue(policy.evaluate(accountId, versionV1).allowed());
    }

    @Test
    void supportOverrideBypassesCooldown() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(1))));
        assertTrue(policy.evaluate(accountId, versionV1, true).allowed());
    }

    @Test
    void majorContentVersionBypassesCooldown() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(1))));
        assertTrue(policy.evaluate(accountId, versionV2Major).allowed());
        // Same major (patch) still cools down.
        UUID v1Patch = UUID.randomUUID();
        versions.put(version(v1Patch, "1.1.0", NOW));
        assertFalse(policy.evaluate(accountId, v1Patch).allowed());
    }

    @Test
    void majorParser() {
        assertEquals(3, AssessmentRetakePolicy.major("3.2.1"));
        assertEquals(2, AssessmentRetakePolicy.major("2.0.0-rc1"));
    }

    private static AssessmentVersion version(UUID id, String semver, Instant created) {
        return new AssessmentVersion(
                id, semver, "ACTIVE", 100, "affinity-v1", HASH, UUID.randomUUID(), created, created.minusSeconds(10));
    }

    private static AffinityVector vector(UUID accountId, UUID versionId, Instant created) {
        float[] values = new float[32];
        BigDecimal[] confidence = new BigDecimal[32];
        for (int i = 0; i < 32; i++) {
            confidence[i] = BigDecimal.ONE;
        }
        return new AffinityVector(
                UUID.randomUUID(),
                accountId,
                versionId,
                "v1",
                "affinity-v1",
                values,
                confidence,
                Map.of(),
                true,
                created,
                null);
    }

    static final class InMemoryVectors implements AffinityVectorRepository {
        final Map<UUID, AffinityVector> current = new ConcurrentHashMap<>();

        @Override
        public AffinityVector create(AffinityVector vector) {
            current.put(vector.accountId(), vector);
            return vector;
        }

        @Override
        public Optional<AffinityVector> findCurrentByAccount(UUID accountId) {
            return Optional.ofNullable(current.get(accountId));
        }

        @Override
        public Optional<AffinityVector> findById(UUID id) {
            return current.values().stream().filter(v -> v.id().equals(id)).findFirst();
        }

        @Override
        public List<AffinityVector> findCurrentMatchingEnabled() {
            return List.of();
        }

        @Override
        public boolean supersedeCurrent(UUID id, UUID accountId, Instant supersededAt) {
            current.remove(accountId);
            return true;
        }

        @Override
        public boolean updateMatchingEnabled(UUID accountId, boolean matchingEnabled) {
            return false;
        }
    }

    static final class InMemoryVersions implements AssessmentVersionRepository {
        final Map<UUID, AssessmentVersion> byId = new ConcurrentHashMap<>();

        void put(AssessmentVersion version) {
            byId.put(version.id(), version);
        }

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
            return byId.values().stream()
                    .filter(v -> v.semanticVersion().equals(semanticVersion))
                    .findFirst();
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
}
