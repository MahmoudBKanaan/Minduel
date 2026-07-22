package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.application.AssessmentRetakePolicy;
import com.minduel.assessment.application.AssessmentRetakePolicy.DenialReason;
import com.minduel.assessment.application.AssessmentRetakePolicy.RetakeDecision;
import com.minduel.assessment.application.ObjectForbiddenException;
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

/**
 * Retake policy (KB §10.5): 30-day cooldown, support-approved override, major content-version
 * exception.
 */
final class AssessmentRetakePolicyTest {
    private static final Instant NOW = Instant.parse("2026-07-28T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String HASH = "5".repeat(64);

    private InMemoryVectors vectors;
    private InMemoryVersions versions;
    private AssessmentRetakePolicy policy;
    private UUID accountId;
    private UUID versionV1;
    private UUID versionV1Patch;
    private UUID versionV2Major;

    @BeforeEach
    void setUp() {
        vectors = new InMemoryVectors();
        versions = new InMemoryVersions();
        policy = new AssessmentRetakePolicy(vectors, versions, CLOCK);
        accountId = UUID.randomUUID();
        versionV1 = UUID.randomUUID();
        versionV1Patch = UUID.randomUUID();
        versionV2Major = UUID.randomUUID();
        versions.put(activeVersion(versionV1, "1.0.0", NOW.minus(Duration.ofDays(120)));
        versions.put(activeVersion(versionV1Patch, "1.2.0", NOW.minus(Duration.ofDays(30)));
        versions.put(activeVersion(versionV2Major, "2.0.0", NOW.minus(Duration.ofDays(2)));
    }

    @Test
    void allowsFirstAssessmentWhenNoCurrentVector() {
        RetakeDecision decision = policy.evaluate(accountId, versionV1);
        assertTrue(decision.allowed());
        assertTrue(decision.reason().isEmpty());
        assertTrue(decision.cooldownEndsAt().isEmpty());
    }

    @Test
    void enforcesThirtyDayCooldownOnSameMajorVersion() {
        Instant completedAt = NOW.minus(Duration.ofDays(10));
        vectors.create(vector(accountId, versionV1, completedAt));

        RetakeDecision decision = policy.evaluate(accountId, versionV1);
        assertFalse(decision.allowed());
        assertEquals(DenialReason.COOLDOWN_ACTIVE, decision.reason().orElseThrow());
        assertEquals(completedAt.plus(Duration.ofDays(30)), decision.cooldownEndsAt().orElseThrow());
        assertEquals(AssessmentRetakePolicy.DEFAULT_COOLDOWN, Duration.ofDays(30));

        assertThrows(
                ObjectForbiddenException.class, () -> policy.requireAllowed(accountId, versionV1, false));
    }

    @Test
    void allowsRetakeAfterCooldownExpires() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(30))));
        // ends == now is not before now → allowed
        assertTrue(policy.evaluate(accountId, versionV1).allowed());

        vectors.current.clear();
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(31))));
        assertTrue(policy.evaluate(accountId, versionV1).allowed());
    }

    @Test
    void supportOverrideBypassesActiveCooldown() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(1))));
        assertFalse(policy.evaluate(accountId, versionV1, false).allowed());
        assertTrue(policy.evaluate(accountId, versionV1, true).allowed());
        policy.requireAllowed(accountId, versionV1, true);
    }

    @Test
    void majorContentVersionExceptionBypassesCooldown() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(1))));

        RetakeDecision major = policy.evaluate(accountId, versionV2Major);
        assertTrue(major.allowed());
        assertTrue(major.reason().isEmpty());

        // Patch/minor within same major still subject to cooldown.
        RetakeDecision patch = policy.evaluate(accountId, versionV1Patch);
        assertFalse(patch.allowed());
        assertEquals(DenialReason.COOLDOWN_ACTIVE, patch.reason().orElseThrow());
    }

    @Test
    void sameVersionIdIsNeverMajorUpgrade() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(5))));
        assertFalse(policy.evaluate(accountId, versionV1).allowed());
    }

    @Test
    void unknownVersionMappingDoesNotAutoBypassCooldown() {
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(2))));
        UUID unknownTarget = UUID.randomUUID();
        // Different id but unknown catalogue row → not treated as major upgrade.
        assertFalse(policy.evaluate(accountId, unknownTarget).allowed());
    }

    @Test
    void customCooldownDurationIsHonoured() {
        AssessmentRetakePolicy shortCooldown =
                new AssessmentRetakePolicy(vectors, versions, CLOCK, Duration.ofDays(7));
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(8))));
        assertTrue(shortCooldown.evaluate(accountId, versionV1).allowed());

        vectors.current.clear();
        vectors.create(vector(accountId, versionV1, NOW.minus(Duration.ofDays(3))));
        RetakeDecision stillCooling = shortCooldown.evaluate(accountId, versionV1);
        assertFalse(stillCooling.allowed());
        assertEquals(
                NOW.minus(Duration.ofDays(3)).plus(Duration.ofDays(7)),
                stillCooling.cooldownEndsAt().orElseThrow());
    }

    @Test
    void rejectsNonPositiveCooldownConfiguration() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentRetakePolicy(vectors, versions, CLOCK, Duration.ZERO));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AssessmentRetakePolicy(vectors, versions, CLOCK, Duration.ofDays(-1)));
    }

    @Test
    void majorParserHandlesSemanticAndPreReleaseTokens() {
        assertEquals(1, AssessmentRetakePolicy.major("1.0.0"));
        assertEquals(2, AssessmentRetakePolicy.major("2.1.3"));
        assertEquals(3, AssessmentRetakePolicy.major("3.0.0-rc1"));
        assertEquals(10, AssessmentRetakePolicy.major("10.2.0+build.5"));
        assertEquals(0, AssessmentRetakePolicy.major("not-a-semver"));
    }

    private static AssessmentVersion activeVersion(UUID id, String semantic, Instant created) {
        return new AssessmentVersion(
                id,
                semantic,
                "ACTIVE",
                100,
                "affinity-v1",
                HASH,
                UUID.randomUUID(),
                created,
                created.minusSeconds(10));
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
            return byId.values().stream().filter(v -> "ACTIVE".equals(v.lifecycle())).toList();
        }

        @Override
        public boolean activate(UUID id, String expectedLifecycle, UUID approvedBy, Instant publishedAt) {
            return false;
        }
    }
}
