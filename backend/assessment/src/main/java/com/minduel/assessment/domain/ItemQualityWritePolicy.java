package com.minduel.assessment.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Prohibits manual production edits of item-quality coefficients outside the controlled
 * calibration / approval workflow (KB §10.3 / §10.5).
 *
 * <p>Coefficients may be applied only when the assessment version is still mutable ({@code DRAFT}
 * or {@code IN_REVIEW}) and the write channel is {@link #CONTROLLED_CALIBRATION_IMPORT}. Active /
 * production-approved catalogue rows are immutable for quality fields.
 */
public final class ItemQualityWritePolicy {
    public static final String CONTROLLED_CALIBRATION_IMPORT = "controlled_calibration_import";

    private static final Set<String> MUTABLE_VERSION_LIFECYCLES =
            Set.of(AssessmentVersionLifecycle.DRAFT.name(), AssessmentVersionLifecycle.IN_REVIEW.name());

    private ItemQualityWritePolicy() {}

    /**
     * @param versionLifecycle catalogue version lifecycle
     * @param writeChannel caller-declared channel (must be controlled import for any write)
     * @throws ItemQualityMutationForbiddenException when the write is not allowed
     */
    public static void assertMayWriteItemQuality(String versionLifecycle, String writeChannel) {
        Objects.requireNonNull(versionLifecycle, "versionLifecycle");
        Objects.requireNonNull(writeChannel, "writeChannel");
        String lifecycle = versionLifecycle.strip().toUpperCase(Locale.ROOT);
        String channel = writeChannel.strip();

        if (!CONTROLLED_CALIBRATION_IMPORT.equals(channel)) {
            throw new ItemQualityMutationForbiddenException(
                    "item quality coefficients may only change via controlled_calibration_import; "
                            + "manual production edits are prohibited (channel="
                            + channel
                            + ")");
        }
        if (!MUTABLE_VERSION_LIFECYCLES.contains(lifecycle)) {
            throw new ItemQualityMutationForbiddenException(
                    "item quality coefficients cannot be edited when assessment version lifecycle is "
                            + lifecycle
                            + "; create a new content version through the approval workflow");
        }
    }

    /**
     * Rejects coefficient documents that claim manual production edit.
     */
    public static void assertCoefficientDocumentPolicy(boolean manualProductionEdit, String workflowChannel) {
        if (manualProductionEdit) {
            throw new ItemQualityMutationForbiddenException(
                    "manual_production_edit=true is never accepted for ACP-1 coefficients");
        }
        if (!CONTROLLED_CALIBRATION_IMPORT.equals(workflowChannel)) {
            throw new ItemQualityMutationForbiddenException(
                    "coefficient workflow.channel must be controlled_calibration_import");
        }
    }

    public static final class ItemQualityMutationForbiddenException extends IllegalStateException {
        public ItemQualityMutationForbiddenException(String message) {
            super(message);
        }
    }
}
