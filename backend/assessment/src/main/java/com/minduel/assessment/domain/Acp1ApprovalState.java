package com.minduel.assessment.domain;

import java.util.Locale;

/**
 * Research / publication approval states for Assessment Content Pack ACP-1 (KB §10.3).
 *
 * <p>Backend production publication is permitted only for {@link #PRODUCTION_APPROVED}.
 */
public enum Acp1ApprovalState {
    CANDIDATE,
    PILOT,
    CALIBRATED,
    PRODUCTION_APPROVED,
    REJECTED,
    DEPRECATED;

    public static Acp1ApprovalState parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("approval state is required");
        }
        String normalized = raw.strip().toUpperCase(Locale.ROOT).replace('-', '_');
        // Accept common aliases from candidate manifests
        if ("CANDIDATE_NOT_PRODUCTION_APPROVED".equals(normalized)
                || "NOT_APPROVED".equals(normalized)
                || "DRAFT".equals(normalized)) {
            return CANDIDATE;
        }
        return Acp1ApprovalState.valueOf(normalized);
    }

    public boolean allowsProductionPublication() {
        return this == PRODUCTION_APPROVED;
    }
}
