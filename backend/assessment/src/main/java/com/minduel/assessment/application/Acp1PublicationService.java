package com.minduel.assessment.application;

import com.minduel.assessment.domain.Acp1ApprovalState;
import com.minduel.assessment.domain.Acp1SignedManifest;
import com.minduel.assessment.domain.AssessmentVersion;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Production publication gate for ACP-1 (KB §10.3). Rejects any version whose signed manifest
 * approval state is not {@code PRODUCTION_APPROVED}.
 */
@Service
public class Acp1PublicationService {

    /**
     * Asserts the signed manifest permits commercial / production catalogue activation.
     *
     * @throws Acp1PublicationRejectedException when state is not PRODUCTION_APPROVED or hashes
     *     disagree with the catalogue version
     */
    public void assertPublicationAllowed(Acp1SignedManifest manifest, AssessmentVersion version) {
        Objects.requireNonNull(manifest, "manifest");
        Objects.requireNonNull(version, "version");
        if (!manifest.isProductionApproved()) {
            throw new Acp1PublicationRejectedException("ACP-1 publication rejected: manifest approval_state is "
                    + manifest.approvalState()
                    + " (require PRODUCTION_APPROVED)");
        }
        if (!version.contentHash().equals(manifest.contentHash())) {
            throw new Acp1PublicationRejectedException(
                    "ACP-1 publication rejected: content hash mismatch between version and manifest");
        }
        if (manifest.approvalState() != Acp1ApprovalState.PRODUCTION_APPROVED) {
            throw new Acp1PublicationRejectedException(
                    "ACP-1 publication rejected: approval state is not PRODUCTION_APPROVED");
        }
    }

    /**
     * Convenience for pack-level publication without a loaded {@link AssessmentVersion} row yet.
     */
    public void assertManifestProductionApproved(Acp1SignedManifest manifest) {
        Objects.requireNonNull(manifest, "manifest");
        if (!manifest.isProductionApproved()) {
            throw new Acp1PublicationRejectedException(
                    "ACP-1 publication rejected: manifest state is not PRODUCTION_APPROVED (was "
                            + manifest.approvalState()
                            + ")");
        }
    }

    public static final class Acp1PublicationRejectedException extends IllegalStateException {
        public Acp1PublicationRejectedException(String message) {
            super(message);
        }
    }
}
