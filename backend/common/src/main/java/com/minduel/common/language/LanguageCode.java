package com.minduel.common.language;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Explicit Minduel content/battle language (KB D-004 / §2.5). Only {@code en} and {@code ar}.
 * Never derived from free-form device locale tags such as {@code en-US} or {@code ar-SA}.
 */
public final class LanguageCode {
    public static final String EN = "en";
    public static final String AR = "ar";
    public static final Set<String> SUPPORTED = Set.of(EN, AR);

    private final String value;

    private LanguageCode(String value) {
        this.value = value;
    }

    public static LanguageCode en() {
        return new LanguageCode(EN);
    }

    public static LanguageCode ar() {
        return new LanguageCode(AR);
    }

    /**
     * Parses an explicit application language selection. Rejects regional tags and unsupported values.
     */
    public static LanguageCode parseExplicit(String raw) {
        Objects.requireNonNull(raw, "language");
        String normalized = raw.strip().toLowerCase(Locale.ROOT);
        if (!SUPPORTED.contains(normalized)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        // Reject if caller passed a BCP-47 tag with region/script (en-us already lowercased still has hyphen)
        if (raw.strip().contains("-") || raw.strip().contains("_")) {
            throw new IllegalArgumentException("regional locale tags are not supported; use en or ar");
        }
        return new LanguageCode(normalized);
    }

    /**
     * Same as {@link #parseExplicit(String)} but returns empty instead of throwing.
     */
    public static Optional<LanguageCode> tryParseExplicit(String raw) {
        try {
            return Optional.of(parseExplicit(raw));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    /**
     * Device locale must never select battle/content language. Always returns empty.
     *
     * @param deviceLocaleTag free-form device locale (ignored)
     */
    @SuppressWarnings("unused")
    public static Optional<LanguageCode> fromDeviceLocale(String deviceLocaleTag) {
        // Explicit product rule: never infer battle language from device locale (ticket 2325).
        return Optional.empty();
    }

    public String value() {
        return value;
    }

    public boolean isArabic() {
        return AR.equals(value);
    }

    public boolean isEnglish() {
        return EN.equals(value);
    }

    public boolean sameAs(LanguageCode other) {
        return other != null && value.equals(other.value);
    }

    public boolean sameAs(String other) {
        return other != null && value.equals(parseExplicit(other).value);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LanguageCode that)) {
            return false;
        }
        return value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public String toString() {
        return value;
    }
}
