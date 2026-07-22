package com.minduel.matchmaking.application;

import com.minduel.matchmaking.application.TenQuestionSetGenerator.ClientSafeSet;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GenerateCommand;
import com.minduel.matchmaking.application.TenQuestionSetGenerator.GeneratedQuestionSet;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Authorised offline audit reproduction of a ten-question battle set (KB §12.4 step 7).
 *
 * <p>Reproduces selection only when the caller supplies the <em>protected seed reference</em>
 * material that was stored server-side at generation time. The raw seed is never part of client
 * APIs or public DTOs; audit tooling loads it from a sealed store after authorisation checks.
 */
public final class QuestionSetAuditTool {
    public static final String AUDIT_PURPOSE = "OFFLINE_QUESTION_SET_REPRODUCTION";

    private final TenQuestionSetGenerator generator;

    public QuestionSetAuditTool(TenQuestionSetGenerator generator) {
        this.generator = Objects.requireNonNull(generator, "generator");
    }

    /**
     * Authorisation context for offline audit. Production wiring must verify admin dual-control /
     * support roles before constructing this record.
     */
    public record AuditAuthorisation(
            UUID auditorAccountId, String purpose, boolean dualControlApproved) {
        public AuditAuthorisation {
            Objects.requireNonNull(auditorAccountId, "auditorAccountId");
            purpose = Objects.requireNonNull(purpose, "purpose").strip();
            if (purpose.isEmpty() || purpose.length() > 80) {
                throw new IllegalArgumentException("purpose invalid");
            }
            if (!dualControlApproved) {
                throw new IllegalArgumentException("dual control approval required for seed access");
            }
            if (!AUDIT_PURPOSE.equals(purpose) && !purpose.startsWith("OFFLINE_")) {
                throw new IllegalArgumentException("unsupported audit purpose");
            }
        }
    }

    /**
     * Server-only seed reference loaded from sealed storage. Never serialise {@link #rawSeed()} to
     * clients; prefer {@link #seedFingerprint()} in logs.
     */
    public record ProtectedSeedReference(byte[] rawSeed, String seedFingerprint) {
        public ProtectedSeedReference {
            Objects.requireNonNull(rawSeed, "rawSeed");
            if (rawSeed.length < 8) {
                throw new IllegalArgumentException("rawSeed too short");
            }
            rawSeed = Arrays.copyOf(rawSeed, rawSeed.length);
            seedFingerprint = Objects.requireNonNull(seedFingerprint, "seedFingerprint").strip();
            if (seedFingerprint.isEmpty()) {
                throw new IllegalArgumentException("seedFingerprint required");
            }
            String actual = TenQuestionSetGenerator.sha256Hex(rawSeed);
            if (!actual.equalsIgnoreCase(seedFingerprint)) {
                throw new IllegalArgumentException("seed fingerprint mismatch");
            }
        }

        public byte[] rawSeed() {
            return Arrays.copyOf(rawSeed, rawSeed.length);
        }

        /** Hex encoding for sealed transport between offline tools — not a client field. */
        public String rawSeedHexForSealedTransport() {
            return HexFormat.of().formatHex(rawSeed);
        }
    }

    /**
     * Offline reproduction result. Includes the set for comparison; {@link #clientSafe()} must be
     * used for any external report surface.
     */
    public record AuditReproduction(
            GeneratedQuestionSet reproduced,
            boolean fingerprintMatched,
            UUID auditorAccountId,
            String purpose) {
        public AuditReproduction {
            Objects.requireNonNull(reproduced, "reproduced");
            Objects.requireNonNull(auditorAccountId, "auditorAccountId");
            Objects.requireNonNull(purpose, "purpose");
        }

        public ClientSafeSet clientSafe() {
            return reproduced.toClientSafe();
        }

        public List<UUID> questionVersionIds() {
            return reproduced.questionVersionIds();
        }
    }

    /**
     * Reproduces the ten-question set offline. Does not persist. Fails closed if authorisation or
     * seed fingerprint is invalid.
     */
    public AuditReproduction reproduce(
            AuditAuthorisation authorisation,
            ProtectedSeedReference seedReference,
            GenerateCommand originalInputs) {
        Objects.requireNonNull(authorisation, "authorisation");
        Objects.requireNonNull(seedReference, "seedReference");
        Objects.requireNonNull(originalInputs, "originalInputs");

        GeneratedQuestionSet reproduced = generator.generateWithProtectedSeed(
                originalInputs, seedReference.rawSeed(), false);

        boolean matched =
                reproduced.seedFingerprint().equalsIgnoreCase(seedReference.seedFingerprint());
        if (!matched) {
            throw new IllegalStateException("reproduced fingerprint mismatch");
        }

        return new AuditReproduction(
                reproduced, true, authorisation.auditorAccountId(), authorisation.purpose());
    }

    /**
     * Verifies a stored set matches reproduction without returning the raw seed in the client-safe
     * payload.
     */
    public boolean matchesStoredSet(
            AuditAuthorisation authorisation,
            ProtectedSeedReference seedReference,
            GenerateCommand originalInputs,
            List<UUID> storedQuestionVersionIds) {
        Objects.requireNonNull(storedQuestionVersionIds, "storedQuestionVersionIds");
        AuditReproduction audit = reproduce(authorisation, seedReference, originalInputs);
        return audit.questionVersionIds().equals(List.copyOf(storedQuestionVersionIds));
    }

    /** Builds a seed reference after validating fingerprint — for sealed audit loaders only. */
    public static ProtectedSeedReference seedReferenceFromRaw(byte[] rawSeed) {
        Objects.requireNonNull(rawSeed, "rawSeed");
        return new ProtectedSeedReference(rawSeed, TenQuestionSetGenerator.sha256Hex(rawSeed));
    }
}
