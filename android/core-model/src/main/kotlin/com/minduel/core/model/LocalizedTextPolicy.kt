package com.minduel.core.model

import java.text.Normalizer
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Safe presentation rules shared by English/Arabic screens. */
public object LocalizedTextPolicy {
    private val aliasPattern: Regex = Regex("^[\\p{L}\\p{N}_-]{3,30}$")

    public fun normalizeAlias(value: String): String = Normalizer.normalize(value.trim(), Normalizer.Form.NFKC)

    /** Arabic and Latin may be mixed; invisible bidi controls and punctuation are rejected. */
    public fun isAliasValid(value: String): Boolean = normalizeAlias(value).matches(aliasPattern)

    /** Isolates mixed-script user content so it cannot reorder surrounding labels or controls. */
    public fun isolateAlias(value: String): String = "\u2068${normalizeAlias(value)}\u2069"

    public fun integer(value: Number, locale: Locale = Locale.getDefault()): String {
        val numeralLocale = if (locale.language == "ar") Locale.forLanguageTag("ar-u-nu-arab") else locale
        val formatted = NumberFormat.getIntegerInstance(numeralLocale).format(value)
        return if (locale.language == "ar") {
            formatted.map { character ->
                when (character) {
                    in '0'..'9' -> "٠١٢٣٤٥٦٧٨٩"[character - '0']
                    ',' -> '٬'
                    else -> character
                }
            }.joinToString("")
        } else {
            formatted
        }
    }

    public fun localTime(value: String, locale: Locale = Locale.getDefault()): String =
        runCatching {
            OffsetDateTime.parse(value).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
        }.getOrDefault(value)
}
