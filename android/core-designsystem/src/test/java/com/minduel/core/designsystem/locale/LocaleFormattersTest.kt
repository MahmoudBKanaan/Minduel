package com.minduel.core.designsystem.locale

import com.minduel.core.model.ContentLanguage
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2330. */
class LocaleFormattersTest {
    @Test
    fun utcRoundTripPreservesInstant() {
        val instant = Instant.parse("2026-07-18T12:00:00Z")
        val iso = LocaleFormatters.toUtcIso(instant)
        assertEquals(instant, LocaleFormatters.fromUtcIso(iso))
        assertTrue(iso.endsWith("Z") || iso.contains("+00:00") || iso.contains("Z"))
    }

    @Test
    fun formatsDateTimeAndDecimalWithoutMutatingInvariant() {
        val instant = Instant.parse("2026-01-15T10:30:00Z")
        val en = LocaleFormatters.formatDateTime(instant, ContentLanguage.ENGLISH, ZoneOffset.UTC)
        val ar = LocaleFormatters.formatDateTime(instant, ContentLanguage.ARABIC, ZoneOffset.UTC)
        assertTrue(en.isNotBlank())
        assertTrue(ar.isNotBlank())
        // Not necessarily equal strings; both non-empty locale presentations.
        val value = BigDecimal("12.5")
        val display = LocaleFormatters.formatDecimal(value, ContentLanguage.ENGLISH, 1, 2)
        assertTrue(display.contains("12"))
        assertEquals(0, value.compareTo(BigDecimal("12.5")))
        assertEquals("10", LocaleFormatters.formatScore(10, ContentLanguage.ENGLISH))
    }

    @Test
    fun formatDateAndTimeNonEmpty() {
        assertTrue(
            LocaleFormatters.formatDate(LocalDate.of(2026, 3, 1), ContentLanguage.ENGLISH).isNotBlank(),
        )
        assertTrue(
            LocaleFormatters.formatTime(LocalTime.of(14, 5), ContentLanguage.ARABIC).isNotBlank(),
        )
    }

    @Test
    fun invariantDecimalDisplayOnly() {
        val inv = InvariantDecimal.of(7)
        assertEquals(0, inv.value.compareTo(BigDecimal.valueOf(7)))
        assertFalse(inv.display(ContentLanguage.ENGLISH).isBlank())
    }
}
