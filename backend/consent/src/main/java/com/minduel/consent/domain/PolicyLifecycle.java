package com.minduel.consent.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Policy document lifecycle (KB policy publication). Product language: draft → review → active →
 * superseded / retired maps to storage values DRAFT, APPROVED, PUBLISHED, SUPERSEDED, RETIRED.
 */
public enum PolicyLifecycle {
    /** Draft authoring. */
    DRAFT,
    /** Review / approved, not yet active for consent. */
    APPROVED,
    /** Active published version accepting consents. */
    PUBLISHED,
    /** Replaced by a newer published version. */
    SUPERSEDED,
    /** Withdrawn from use. */
    RETIRED;

    public boolean isActive() {
        return this == PUBLISHED;
    }

    public boolean isTerminal() {
        return this == RETIRED;
    }

    public Set<PolicyLifecycle> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(APPROVED);
            case APPROVED -> EnumSet.of(PUBLISHED, RETIRED);
            case PUBLISHED -> EnumSet.of(SUPERSEDED, RETIRED);
            case SUPERSEDED -> EnumSet.of(RETIRED);
            case RETIRED -> EnumSet.noneOf(PolicyLifecycle.class);
        };
    }

    public boolean canTransitionTo(PolicyLifecycle target) {
        return target != null && allowedTransitions().contains(target);
    }

    public static PolicyLifecycle parse(String raw) {
        Objects.requireNonNull(raw, "lifecycle");
        String normalised = raw.strip().toUpperCase(Locale.ROOT);
        // Product aliases.
        return switch (normalised) {
            case "REVIEW" -> APPROVED;
            case "ACTIVE" -> PUBLISHED;
            default -> PolicyLifecycle.valueOf(normalised);
        };
    }
}
