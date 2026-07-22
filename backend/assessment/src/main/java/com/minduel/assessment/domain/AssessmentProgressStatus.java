package com.minduel.assessment.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Owner-scoped assessment attempt status (KB FR-006 resume/complete). */
public enum AssessmentProgressStatus {
    IN_PROGRESS,
    COMPLETED,
    INVALIDATED;

    public Set<AssessmentProgressStatus> allowedTransitions() {
        return switch (this) {
            case IN_PROGRESS -> EnumSet.of(COMPLETED, INVALIDATED);
            case COMPLETED, INVALIDATED -> EnumSet.noneOf(AssessmentProgressStatus.class);
        };
    }

    public boolean canTransitionTo(AssessmentProgressStatus target) {
        return target != null && allowedTransitions().contains(target);
    }

    public boolean acceptsResponses() {
        return this == IN_PROGRESS;
    }

    public static AssessmentProgressStatus parse(String raw) {
        Objects.requireNonNull(raw, "status");
        return AssessmentProgressStatus.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    }
}
