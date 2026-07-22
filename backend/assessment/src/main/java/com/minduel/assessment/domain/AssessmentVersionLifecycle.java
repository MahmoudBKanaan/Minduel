package com.minduel.assessment.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Assessment catalogue version lifecycle (KB affinity assessment governance). Production activation
 * is only from {@link #APPROVED} to {@link #ACTIVE} under hard gates.
 */
public enum AssessmentVersionLifecycle {
    DRAFT,
    IN_REVIEW,
    APPROVED,
    ACTIVE,
    SUSPENDED,
    RETIRED;

    public Set<AssessmentVersionLifecycle> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(IN_REVIEW, RETIRED);
            case IN_REVIEW -> EnumSet.of(APPROVED, DRAFT, RETIRED);
            case APPROVED -> EnumSet.of(ACTIVE, RETIRED, IN_REVIEW);
            case ACTIVE -> EnumSet.of(SUSPENDED, RETIRED);
            case SUSPENDED -> EnumSet.of(ACTIVE, RETIRED);
            case RETIRED -> EnumSet.noneOf(AssessmentVersionLifecycle.class);
        };
    }

    public boolean canTransitionTo(AssessmentVersionLifecycle target) {
        return target != null && allowedTransitions().contains(target);
    }

    public boolean isProductionActive() {
        return this == ACTIVE;
    }

    public static AssessmentVersionLifecycle parse(String raw) {
        Objects.requireNonNull(raw, "lifecycle");
        return AssessmentVersionLifecycle.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    }
}
