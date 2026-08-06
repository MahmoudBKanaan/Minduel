package com.minduel.common.language;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Ticket 2325 — explicit en/ar only; never device locale inference. */
class LanguageCodeTest {

    @Test
    void parsesExplicitEnAndAr() {
        assertEquals("en", LanguageCode.parseExplicit("en").value());
        assertEquals("ar", LanguageCode.parseExplicit("AR").value());
    }

    @Test
    void rejectsUnsupportedAndRegionalTags() {
        assertThrows(IllegalArgumentException.class, () -> LanguageCode.parseExplicit("fr"));
        assertThrows(IllegalArgumentException.class, () -> LanguageCode.parseExplicit("en-US"));
        assertThrows(IllegalArgumentException.class, () -> LanguageCode.parseExplicit("ar_SA"));
        assertThrows(IllegalArgumentException.class, () -> LanguageCode.parseExplicit(""));
    }

    @Test
    void neverInfersFromDeviceLocale() {
        assertTrue(LanguageCode.fromDeviceLocale("en-US").isEmpty());
        assertTrue(LanguageCode.fromDeviceLocale("ar").isEmpty());
        assertTrue(LanguageCode.fromDeviceLocale(null).isEmpty());
    }

    @Test
    void tryParse() {
        assertTrue(LanguageCode.tryParseExplicit("en").isPresent());
        assertFalse(LanguageCode.tryParseExplicit("de").isPresent());
    }
}
