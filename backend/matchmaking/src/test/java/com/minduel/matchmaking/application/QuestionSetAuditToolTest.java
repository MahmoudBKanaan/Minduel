package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.PairCentroidCalculator.PairCentroid;
import com.minduel.matchmaking.application.QuestionSetAuditTool.AuditAuthorisation;
import com.minduel.matchmaking.application.QuestionSetAuditTool.AuditReproduction;
import com.minduel.matchmaking.application.QuestionSetAuditTool.ProtectedSeedReference;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GenerateCommand;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GeneratedQuestionSet;
import com.minduel.matchmaking.application.port.BattleQuestionSetPort;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class QuestionSetAuditToolTest {
    private TenQuestionSetGenerator generator;
    private QuestionSetAuditTool audit;
    private GenerateCommand inputs;
    private GeneratedQuestionSet original;

    @BeforeEach
    void setUp() {
        generator = new TenQuestionSetGenerator(new NoopPersistence());
        audit = new QuestionSetAuditTool(generator);
        PairCentroid centroid = PairCentroidCalculator.compute(
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE),
                filled(BigDecimal.ONE));
        List<QuestionCandidate> pool = pool(15);
        inputs = new GenerateCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "en",
                pool,
                centroid,
                filled(BigDecimal.ONE),
                Set.of(),
                Set.of(),
                Set.of(),
                3.0d);
        original = generator.generate(inputs);
    }

    @Test
    void authorisedOfflineAuditReproducesSetFromProtectedSeedReference() {
        ProtectedSeedReference ref =
                QuestionSetAuditTool.seedReferenceFromRaw(original.protectedSeed());
        assertEquals(original.seedFingerprint(), ref.seedFingerprint());

        AuditAuthorisation auth = new AuditAuthorisation(
                UUID.randomUUID(), QuestionSetAuditTool.AUDIT_PURPOSE, true);
        AuditReproduction reproduction = audit.reproduce(auth, ref, inputs);

        assertTrue(reproduction.fingerprintMatched());
        assertEquals(original.questionVersionIds(), reproduction.questionVersionIds());
        assertEquals(original.seedFingerprint(), reproduction.clientSafe().seedFingerprint());
        // Client-safe surface has no raw seed field.
        assertTrue(
                java.util.Arrays.stream(
                                TenQuestionSetGenerator.ClientSafeSet.class.getRecordComponents())
                        .noneMatch(c -> c.getName().equals("protectedSeed")
                                || c.getName().equals("rawSeed")));
    }

    @Test
    void matchesStoredSetWithoutExposingSeedToClientPayload() {
        ProtectedSeedReference ref =
                QuestionSetAuditTool.seedReferenceFromRaw(original.protectedSeed());
        AuditAuthorisation auth = new AuditAuthorisation(
                UUID.randomUUID(), QuestionSetAuditTool.AUDIT_PURPOSE, true);
        assertTrue(audit.matchesStoredSet(auth, ref, inputs, original.questionVersionIds()));
        List<UUID> wrong = new ArrayList<>(original.questionVersionIds());
        wrong.set(0, UUID.randomUUID());
        assertFalse(audit.matchesStoredSet(auth, ref, inputs, wrong));
    }

    @Test
    void rejectsFingerprintMismatchAndMissingDualControl() {
        byte[] tampered = original.protectedSeed().clone();
        tampered[0] ^= 0x01;
        assertThrows(
                IllegalArgumentException.class,
                () -> new ProtectedSeedReference(tampered, original.seedFingerprint()));

        assertThrows(
                IllegalArgumentException.class,
                () -> new AuditAuthorisation(UUID.randomUUID(), "OFFLINE_X", false));
    }

    @Test
    void seedReferenceHexIsForSealedTransportOnly() {
        ProtectedSeedReference ref =
                QuestionSetAuditTool.seedReferenceFromRaw(original.protectedSeed());
        assertEquals(64, ref.rawSeedHexForSealedTransport().length());
        // Fingerprint is SHA-256 of seed, not the seed hex itself (unless length happens to match).
        assertEquals(64, ref.seedFingerprint().length());
        assertFalse(ref.seedFingerprint().isBlank());
    }

    private static List<QuestionCandidate> pool(int n) {
        List<QuestionCandidate> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            list.add(new QuestionCandidate(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    "en",
                    true,
                    true,
                    true,
                    true,
                    Set.of(),
                    2 + (i % 3),
                    List.of("t" + (i % 4)),
                    filled(BigDecimal.ONE),
                    new BigDecimal("0.5")));
        }
        return list;
    }

    private static BigDecimal[] filled(BigDecimal v) {
        BigDecimal[] a = new BigDecimal[32];
        Arrays.fill(a, v);
        return a;
    }

    private static final class NoopPersistence implements BattleQuestionSetPort {
        @Override
        public void persistTenQuestionSet(
                UUID battleId,
                UUID competitionVersionId,
                List<UUID> questionVersionIds,
                String formulaVersion,
                String seedFingerprint) {
            // no-op for audit tests
        }
    }
}
