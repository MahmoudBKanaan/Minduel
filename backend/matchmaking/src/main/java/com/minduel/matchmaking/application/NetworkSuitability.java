package com.minduel.matchmaking.application;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Network suitability for pairing (KB §11.3 / matching-objective).
 *
 * <p>Allowed inputs only:
 *
 * <ul>
 *   <li>coarse approved region group (media/region partition token — never nationality or exact
 *       location)
 *   <li>predicted media viability class
 * </ul>
 *
 * <p>Prohibited inputs: nationality, ethnicity, exact location / GPS. Callers must not pass those
 * fields; this type has no API for them.
 */
public final class NetworkSuitability {
    public static final MathContext MATH = MathContext.DECIMAL64;
    public static final int SCALE = 6;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private static final Pattern REGION_TOKEN = Pattern.compile("^[A-Za-z0-9._-]{1,40}$");
    private static final Set<String> PROHIBITED_TOKEN_HINTS = Set.of(
            "nationality",
            "ethnicity",
            "ethnic",
            "race",
            "gps",
            "lat",
            "lon",
            "longitude",
            "latitude",
            "address",
            "city",
            "street");

    public enum MediaViability {
        LOW,
        MEDIUM,
        HIGH
    }

    private NetworkSuitability() {}

    /**
     * Unit-interval suitability from coarse region agreement and media viability.
     *
     * @param regionGroupA coarse region of A (e.g. {@code eu-west}, {@code global})
     * @param regionGroupB coarse region of B
     * @param mediaViabilityA predicted media class for A
     * @param mediaViabilityB predicted media class for B
     */
    public static BigDecimal compute(
            String regionGroupA,
            String regionGroupB,
            MediaViability mediaViabilityA,
            MediaViability mediaViabilityB) {
        String regionA = requireCoarseRegion(regionGroupA, "regionGroupA");
        String regionB = requireCoarseRegion(regionGroupB, "regionGroupB");
        Objects.requireNonNull(mediaViabilityA, "mediaViabilityA");
        Objects.requireNonNull(mediaViabilityB, "mediaViabilityB");

        BigDecimal regionScore = sameCoarseRegion(regionA, regionB) ? BigDecimal.ONE : bd("0.45");
        BigDecimal mediaScore = mediaPairScore(mediaViabilityA, mediaViabilityB);
        // Equal weight on allowed inputs only.
        return regionScore
                .add(mediaScore, MATH)
                .divide(BigDecimal.valueOf(2), MATH)
                .setScale(SCALE, ROUNDING);
    }

    public static boolean sameCoarseRegion(String regionGroupA, String regionGroupB) {
        return requireCoarseRegion(regionGroupA, "regionGroupA")
                .equalsIgnoreCase(requireCoarseRegion(regionGroupB, "regionGroupB"));
    }

    /**
     * Maps network class / prediction labels used on join commands when available.
     *
     * @throws IllegalArgumentException for unknown labels
     */
    public static MediaViability parseMediaViability(String label) {
        Objects.requireNonNull(label, "label");
        return MediaViability.valueOf(label.strip().toUpperCase(Locale.ROOT));
    }

    private static BigDecimal mediaPairScore(MediaViability a, MediaViability b) {
        int rankA = mediaRank(a);
        int rankB = mediaRank(b);
        int min = Math.min(rankA, rankB);
        // Both HIGH → 1.0; min MEDIUM → 0.75; min LOW → 0.45
        return switch (min) {
            case 2 -> BigDecimal.ONE;
            case 1 -> bd("0.75");
            default -> bd("0.45");
        };
    }

    private static int mediaRank(MediaViability v) {
        return switch (v) {
            case LOW -> 0;
            case MEDIUM -> 1;
            case HIGH -> 2;
        };
    }

    private static String requireCoarseRegion(String region, String name) {
        Objects.requireNonNull(region, name);
        String token = region.strip();
        if (!REGION_TOKEN.matcher(token).matches()) {
            throw new IllegalArgumentException(name + " is not a valid coarse region token");
        }
        String lower = token.toLowerCase(Locale.ROOT);
        for (String hint : PROHIBITED_TOKEN_HINTS) {
            if (lower.contains(hint)) {
                throw new IllegalArgumentException(
                        name + " must not encode nationality, ethnicity or exact location");
            }
        }
        return token;
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
