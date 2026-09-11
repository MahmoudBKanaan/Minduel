package com.minduel.core.designsystem.locale

import com.minduel.core.model.ContentLanguage
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Locale-aware presentation of dates, times and decimals (ticket 2330 / KB §34).
 *
 * Persistence remains UTC ([Instant]) and invariant numerics ([BigDecimal] / IEEE values).
 * Formatters only affect display.
 */
public object LocaleFormatters {
    public val Utc: ZoneId = ZoneOffset.UTC

    public fun localeFor(language: ContentLanguage): Locale =
        when (language) {
            ContentLanguage.ENGLISH -> Locale.forLanguageTag("en")
            ContentLanguage.ARABIC -> Locale.forLanguageTag("ar")
        }

    /**
     * Formats an instant for UI in the participant's content language and display zone.
     * The stored value must remain UTC; [displayZone] is presentation only.
     */
    public fun formatDateTime(
        instant: Instant,
        language: ContentLanguage,
        displayZone: ZoneId = ZoneId.systemDefault(),
        style: FormatStyle = FormatStyle.MEDIUM,
    ): String {
        val formatter = DateTimeFormatter.ofLocalizedDateTime(style).withLocale(localeFor(language))
        return formatter.format(instant.atZone(displayZone))
    }

    public fun formatDate(
        date: LocalDate,
        language: ContentLanguage,
        style: FormatStyle = FormatStyle.MEDIUM,
    ): String {
        val formatter = DateTimeFormatter.ofLocalizedDate(style).withLocale(localeFor(language))
        return formatter.format(date)
    }

    public fun formatTime(
        time: LocalTime,
        language: ContentLanguage,
        style: FormatStyle = FormatStyle.SHORT,
    ): String {
        val formatter = DateTimeFormatter.ofLocalizedTime(style).withLocale(localeFor(language))
        return formatter.format(time)
    }

    /**
     * Formats a decimal for display. Does not alter the invariant [value] used for scoring/storage.
     */
    public fun formatDecimal(
        value: BigDecimal,
        language: ContentLanguage,
        minFractionDigits: Int = 0,
        maxFractionDigits: Int = 2,
    ): String {
        val symbols = DecimalFormatSymbols(localeFor(language))
        val pattern =
            buildString {
                append("#,##0")
                if (maxFractionDigits > 0) {
                    append('.')
                    append("0".repeat(minFractionDigits.coerceAtLeast(0)))
                    append("#".repeat((maxFractionDigits - minFractionDigits).coerceAtLeast(0)))
                }
            }
        val format = DecimalFormat(pattern, symbols)
        format.roundingMode = RoundingMode.HALF_EVEN
        format.minimumFractionDigits = minFractionDigits
        format.maximumFractionDigits = maxFractionDigits
        return format.format(value)
    }

    public fun formatScore(score: Int, language: ContentLanguage): String =
        formatDecimal(BigDecimal.valueOf(score.toLong()), language, 0, 0)

    /** Round-trip helper: persist as Instant UTC ISO-8601. */
    public fun toUtcIso(instant: Instant): String = DateTimeFormatter.ISO_INSTANT.format(instant)

    public fun fromUtcIso(value: String): Instant = Instant.parse(value)
}

/**
 * Invariant numeric holder for peer scores / XP that must not be locale-shaped in storage.
 */
public data class InvariantDecimal(val value: BigDecimal) {
    init {
        require(value.scale() <= 6) { "invariant decimals use at most 6 fractional digits" }
    }

    public fun display(language: ContentLanguage, maxFractionDigits: Int = 2): String =
        LocaleFormatters.formatDecimal(value, language, 0, maxFractionDigits)

    public companion object {
        public fun of(score: Int): InvariantDecimal = InvariantDecimal(BigDecimal.valueOf(score.toLong()))
    }
}
