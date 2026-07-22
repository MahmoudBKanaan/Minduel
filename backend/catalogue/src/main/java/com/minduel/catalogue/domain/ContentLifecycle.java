package com.minduel.catalogue.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Catalogue content lifecycle (KB §13.1): DRAFT, Review ({@link #IN_REVIEW}), APPROVED, ACTIVE,
 * SUSPENDED and RETIRED with an explicit transition matrix. Applies to competitions, questions and
 * related governed content versions.
 */
public enum ContentLifecycle {
    /** Incomplete authoring; not visible to participants. */
    DRAFT,
    /** Submitted for bilingual, safety and product review. */
    IN_REVIEW,
    /** Approved but not necessarily active. */
    APPROVED,
    /** Eligible for discovery and battle selection. */
    ACTIVE,
    /** Immediately ineligible due to safety, legal or quality concern. */
    SUSPENDED,
    /** No longer served; historical battles retain references. */
    RETIRED;

    /**
     * Explicit permitted transitions (KB §13.1).
     *
     * <ul>
     *   <li>DRAFT → IN_REVIEW, RETIRED
     *   <li>IN_REVIEW → APPROVED, DRAFT, RETIRED
     *   <li>APPROVED → ACTIVE, IN_REVIEW, RETIRED
     *   <li>ACTIVE → SUSPENDED, RETIRED (edits create a new version; no in-place edit transition)
     *   <li>SUSPENDED → ACTIVE, RETIRED
     *   <li>RETIRED → ∅
     * </ul>
     */
    public Set<ContentLifecycle> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(IN_REVIEW, RETIRED);
            case IN_REVIEW -> EnumSet.of(APPROVED, DRAFT, RETIRED);
            case APPROVED -> EnumSet.of(ACTIVE, IN_REVIEW, RETIRED);
            case ACTIVE -> EnumSet.of(SUSPENDED, RETIRED);
            case SUSPENDED -> EnumSet.of(ACTIVE, RETIRED);
            case RETIRED -> EnumSet.noneOf(ContentLifecycle.class);
        };
    }

    public boolean canTransitionTo(ContentLifecycle target) {
        return target != null && allowedTransitions().contains(target);
    }

    public void requireTransition(ContentLifecycle target) {
        if (!canTransitionTo(target)) {
            throw new IllegalStateException("Illegal content lifecycle transition " + this + " → " + target);
        }
    }

    /** True when content may be served to participants for discovery or battles. */
    public boolean isServable() {
        return this == ACTIVE;
    }

    public boolean isTerminal() {
        return this == RETIRED;
    }

    public boolean allowsAuthorEdit() {
        return this == DRAFT || this == IN_REVIEW;
    }

    public static ContentLifecycle parse(String raw) {
        Objects.requireNonNull(raw, "lifecycle");
        String normalized = raw.strip().toUpperCase(Locale.ROOT);
        // KB wording "Review" maps to IN_REVIEW.
        if ("REVIEW".equals(normalized)) {
            return IN_REVIEW;
        }
        return ContentLifecycle.valueOf(normalized);
    }
}
