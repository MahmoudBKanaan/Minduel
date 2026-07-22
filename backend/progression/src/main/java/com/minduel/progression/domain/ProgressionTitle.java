package com.minduel.progression.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Objects;

/**
 * Ten progressive title bands derived from total experience (KB BR-035 / §14.6 / Appendix B).
 *
 * <p>{@code TitleIndex = min(floor(totalExperience / 100), 9)}. Stable keys are English identifiers
 * for contracts and analytics; display copy is product-localised separately.
 */
public enum ProgressionTitle {
    STARTER(0, "STARTER"),
    EXPLORER(1, "EXPLORER"),
    CONVERSATIONALIST(2, "CONVERSATIONALIST"),
    CHALLENGER(3, "CHALLENGER"),
    THINKER(4, "THINKER"),
    STRATEGIST(5, "STRATEGIST"),
    SCHOLAR(6, "SCHOLAR"),
    EXPERT_PLAYER(7, "EXPERT_PLAYER"),
    CHAMPION(8, "CHAMPION"),
    MASTER_PLAYER(9, "MASTER_PLAYER");

    public static final int MIN_INDEX = 0;
    public static final int MAX_INDEX = 9;
    public static final BigDecimal BAND_WIDTH = new BigDecimal("100.00");

    private final int index;
    private final String stableKey;

    ProgressionTitle(int index, String stableKey) {
        this.index = index;
        this.stableKey = stableKey;
    }

    public int index() {
        return index;
    }

    public short indexAsShort() {
        return (short) index;
    }

    /** Stable machine key (e.g. {@code EXPERT_PLAYER}). */
    public String stableKey() {
        return stableKey;
    }

    public static ProgressionTitle fromIndex(int index) {
        if (index < MIN_INDEX || index > MAX_INDEX) {
            throw new IllegalArgumentException("title index must be 0..9");
        }
        return values()[index];
    }

    public static ProgressionTitle fromIndex(short index) {
        return fromIndex((int) index);
    }

    /**
     * Resolves a title from authoritative total experience.
     *
     * <p>{@code min(floor(total / 100), 9)}.
     */
    public static ProgressionTitle fromTotalExperience(Experience total) {
        Objects.requireNonNull(total, "total");
        return fromTotalExperience(total.value());
    }

    public static ProgressionTitle fromTotalExperience(BigDecimal totalExperience) {
        Objects.requireNonNull(totalExperience, "totalExperience");
        Experience validated = Experience.of(totalExperience);
        int band = validated
                .value()
                .divide(BAND_WIDTH, 0, RoundingMode.FLOOR)
                .intValueExact();
        if (band > MAX_INDEX) {
            band = MAX_INDEX;
        }
        if (band < MIN_INDEX) {
            band = MIN_INDEX;
        }
        return fromIndex(band);
    }

    public static ProgressionTitle fromStableKey(String key) {
        Objects.requireNonNull(key, "key");
        String normalised = key.strip().toUpperCase(Locale.ROOT);
        for (ProgressionTitle title : values()) {
            if (title.stableKey.equals(normalised) || title.name().equals(normalised)) {
                return title;
            }
        }
        throw new IllegalArgumentException("unknown progression title key: " + key);
    }
}
