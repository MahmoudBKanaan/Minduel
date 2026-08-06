package com.minduel.assessment.domain;

import com.minduel.common.language.LanguageCode;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Language-neutral Affinity Vector calculation result paired with the assessment language and
 * calibration version that produced it (ticket 2328 / KB §10).
 *
 * <p>Numeric components are independent of natural language; provenance is mandatory metadata.
 */
public record AffinityVectorProvenance(
        AffinityVector32 vector, LanguageCode assessmentLanguage, String calibrationVersion) {
    public static final String FLAG_ASSESSMENT_LANGUAGE = "assessmentLanguage";
    public static final String FLAG_CALIBRATION_VERSION = "calibrationVersion";

    public AffinityVectorProvenance {
        Objects.requireNonNull(vector, "vector");
        Objects.requireNonNull(assessmentLanguage, "assessmentLanguage");
        calibrationVersion = requireCalibration(calibrationVersion);
    }

    public static AffinityVectorProvenance of(
            AffinityVector32 vector, String assessmentLanguage, String calibrationVersion) {
        return new AffinityVectorProvenance(vector, LanguageCode.parseExplicit(assessmentLanguage), calibrationVersion);
    }

    /** Merge provenance into quality flags without altering vector numerics. */
    public Map<String, Object> toQualityFlags(Map<String, Object> base) {
        Map<String, Object> flags = new HashMap<>(base == null ? Map.of() : base);
        flags.put(FLAG_ASSESSMENT_LANGUAGE, assessmentLanguage.value());
        flags.put(FLAG_CALIBRATION_VERSION, calibrationVersion);
        return Map.copyOf(flags);
    }

    public static LanguageCode languageFromFlags(Map<String, Object> flags) {
        Objects.requireNonNull(flags, "flags");
        Object raw = flags.get(FLAG_ASSESSMENT_LANGUAGE);
        if (!(raw instanceof String s)) {
            throw new IllegalArgumentException("qualityFlags must include assessmentLanguage");
        }
        return LanguageCode.parseExplicit(s);
    }

    public static String calibrationFromFlags(Map<String, Object> flags) {
        Objects.requireNonNull(flags, "flags");
        Object raw = flags.get(FLAG_CALIBRATION_VERSION);
        if (!(raw instanceof String s) || s.isBlank()) {
            throw new IllegalArgumentException("qualityFlags must include calibrationVersion");
        }
        return s.trim();
    }

    public static void requireProvenance(Map<String, Object> flags) {
        languageFromFlags(flags);
        calibrationFromFlags(flags);
    }

    private static String requireCalibration(String value) {
        String normalized = Objects.requireNonNull(value, "calibrationVersion").trim();
        if (normalized.isEmpty() || normalized.length() > 40) {
            throw new IllegalArgumentException("calibrationVersion must contain 1 to 40 characters");
        }
        return normalized;
    }
}
