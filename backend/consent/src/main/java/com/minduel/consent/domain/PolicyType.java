package com.minduel.consent.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Versioned policy / consent categories (KB privacy and consent model).
 *
 * <p>Mandatory types require acceptance for account eligibility. Product analytics and marketing
 * remain granular, withdrawable preferences.
 */
public enum PolicyType {
    /** Platform terms of service — mandatory. */
    TERMS(true),
    /** Privacy notice / notice of processing — mandatory. */
    PRIVACY(true),
    /** Community rules of engagement — mandatory. */
    COMMUNITY_RULES(true),
    /** Explicit informed consent for assessment profiling — mandatory for the product experience. */
    PROFILING(true),
    /** Consent for using affinity data in matching — mandatory for the product experience. */
    MATCHING_USE(true),
    /** Optional product analytics — optional granular. */
    OPTIONAL_ANALYTICS(false),
    /** Direct marketing communications — optional; off by default. */
    MARKETING(false);

    private final boolean mandatory;

    PolicyType(boolean mandatory) {
        this.mandatory = mandatory;
    }

    /** Whether acceptance is required for live platform eligibility. */
    public boolean isMandatory() {
        return mandatory;
    }

    /** Optional processing preferences that may be withdrawn without account closure. */
    public boolean isOptional() {
        return !mandatory;
    }

    public static Set<PolicyType> mandatoryTypes() {
        return Arrays.stream(values()).filter(PolicyType::isMandatory).collect(Collectors.toUnmodifiableSet());
    }

    public static Set<PolicyType> optionalTypes() {
        return Arrays.stream(values()).filter(PolicyType::isOptional).collect(Collectors.toUnmodifiableSet());
    }

    public static PolicyType parse(String raw) {
        Objects.requireNonNull(raw, "policyType");
        String normalised = raw.strip().toUpperCase(Locale.ROOT);
        // API / legacy alias for privacy notice content.
        if ("PRIVACY_NOTICE".equals(normalised)) {
            return PRIVACY;
        }
        try {
            return PolicyType.valueOf(normalised);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported policy type: " + raw, ex);
        }
    }

    public static Optional<PolicyType> tryParse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(parse(raw));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
