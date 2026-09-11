package com.minduel.assessment.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Signed ACP-1 publication manifest (content hash, weight hash, calibration version, analysis
 * commit, approval state, approvers). Immutable evidence for production gates (KB §10.3).
 */
public record Acp1SignedManifest(
        String assessmentId,
        String assessmentVersion,
        Acp1ApprovalState approvalState,
        String contentHash,
        String weightHash,
        String calibrationVersion,
        String analysisCommit,
        UUID authorId,
        UUID reviewerId,
        UUID productionApproverId,
        Instant signedAt,
        String signatureAlg,
        String signatureValue) {

    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");

    public Acp1SignedManifest {
        Objects.requireNonNull(assessmentId, "assessmentId");
        if (!"ACP-1".equals(assessmentId.strip())) {
            throw new IllegalArgumentException("assessmentId must be ACP-1");
        }
        assessmentId = "ACP-1";
        assessmentVersion = requireNonBlank(assessmentVersion, "assessmentVersion");
        Objects.requireNonNull(approvalState, "approvalState");
        contentHash = normalizeHash(contentHash, "contentHash");
        weightHash = normalizeHash(weightHash, "weightHash");
        calibrationVersion = requireNonBlank(calibrationVersion, "calibrationVersion");
        analysisCommit = requireNonBlank(analysisCommit, "analysisCommit");
        Objects.requireNonNull(authorId, "authorId");
        Objects.requireNonNull(reviewerId, "reviewerId");
        if (authorId.equals(reviewerId)) {
            throw new IllegalArgumentException("authorId and reviewerId must differ");
        }
        Objects.requireNonNull(signedAt, "signedAt");
        signatureAlg = requireNonBlank(signatureAlg, "signatureAlg");
        signatureValue = requireNonBlank(signatureValue, "signatureValue");
        if (approvalState == Acp1ApprovalState.PRODUCTION_APPROVED) {
            if (productionApproverId == null) {
                throw new IllegalArgumentException("PRODUCTION_APPROVED requires productionApproverId");
            }
            if (productionApproverId.equals(authorId) || productionApproverId.equals(reviewerId)) {
                throw new IllegalArgumentException("productionApproverId must differ from author and reviewer");
            }
        }
    }

    public boolean isProductionApproved() {
        return approvalState.allowsProductionPublication();
    }

    private static String normalizeHash(String hash, String field) {
        String h = Objects.requireNonNull(hash, field).strip().toLowerCase(Locale.ROOT);
        if (!SHA_256.matcher(h).matches()) {
            throw new IllegalArgumentException(field + " must be lowercase SHA-256");
        }
        return h;
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.strip();
    }
}
