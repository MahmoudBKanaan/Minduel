package com.minduel.progression.application;

import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ProgressionTitle;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;

/**
 * Derives title band and localisation keys from total experience (KB FR-036 / BR-035 / Appendix B).
 *
 * <p>{@code TitleIndex = min(floor(totalExperience / 100), 9)}. English and Arabic product strings
 * are resolved via localisation keys; titles are not editable profile fields.
 */
@Service
public final class TitleService {
    public static final String EN_KEY_PREFIX = "progression.title.en.";
    public static final String AR_KEY_PREFIX = "progression.title.ar.";

    public record ResolvedTitle(
            int index,
            String stableKey,
            String englishLocalisationKey,
            String arabicLocalisationKey) {
        public ResolvedTitle {
            if (index < ProgressionTitle.MIN_INDEX || index > ProgressionTitle.MAX_INDEX) {
                throw new IllegalArgumentException("title index must be 0..9");
            }
            Objects.requireNonNull(stableKey, "stableKey");
            Objects.requireNonNull(englishLocalisationKey, "englishLocalisationKey");
            Objects.requireNonNull(arabicLocalisationKey, "arabicLocalisationKey");
        }
    }

    public TitleService() {}

    /**
     * Computes {@code min(floor(totalExperience / 100), 9)} and returns English/Arabic localisation
     * keys for the band.
     */
    public ResolvedTitle resolve(Experience totalExperience) {
        Objects.requireNonNull(totalExperience, "totalExperience");
        return resolve(totalExperience.value());
    }

    public ResolvedTitle resolve(BigDecimal totalExperience) {
        Objects.requireNonNull(totalExperience, "totalExperience");
        int index = titleIndex(totalExperience);
        ProgressionTitle title = ProgressionTitle.fromIndex(index);
        String slug = localisationSlug(title);
        return new ResolvedTitle(
                index,
                title.stableKey(),
                EN_KEY_PREFIX + slug,
                AR_KEY_PREFIX + slug);
    }

    /** Pure title-index formula for tests and projections. */
    public int titleIndex(BigDecimal totalExperience) {
        Objects.requireNonNull(totalExperience, "totalExperience");
        Experience validated = Experience.of(totalExperience);
        int band = validated
                .value()
                .divide(ProgressionTitle.BAND_WIDTH, 0, RoundingMode.FLOOR)
                .intValueExact();
        return Math.min(Math.max(band, ProgressionTitle.MIN_INDEX), ProgressionTitle.MAX_INDEX);
    }

    public int titleIndex(Experience totalExperience) {
        Objects.requireNonNull(totalExperience, "totalExperience");
        return titleIndex(totalExperience.value());
    }

    /**
     * Wire-safe title key for {@code EXPERIENCE_UPDATED} ({@code progression.title.starter} style).
     */
    public String eventTitleKey(Experience totalExperience) {
        ProgressionTitle title = ProgressionTitle.fromTotalExperience(totalExperience);
        return "progression.title." + localisationSlug(title);
    }

    private static String localisationSlug(ProgressionTitle title) {
        return title.stableKey().toLowerCase(Locale.ROOT).replace('_', '.');
    }
}
