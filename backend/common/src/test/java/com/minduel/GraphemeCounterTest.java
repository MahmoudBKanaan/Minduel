package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.validation.GraphemeCounter;
import org.junit.jupiter.api.Test;

class GraphemeCounterTest {

    @Test
    void countsArabicLettersAsGraphemes() {
        String arabic = "مرحبا"; // 5 letters
        assertEquals(5, GraphemeCounter.count(arabic));
        assertTrue(GraphemeCounter.isSafeText(arabic));
        assertEquals(5, GraphemeCounter.requireWithin(arabic, 3, 30));
    }

    @Test
    void countsEmojiAndSkinToneAsSingleClustersWhereApplicable() {
        // Single emoji
        assertEquals(1, GraphemeCounter.count("😀"));
        // Family ZWJ sequence is typically one extended grapheme cluster
        String family = "👨\u200D👩\u200D👧\u200D👦";
        assertEquals(1, GraphemeCounter.count(family));
        // Flag emoji (regional indicators) — one cluster
        assertEquals(1, GraphemeCounter.count("🇺🇸"));
    }

    @Test
    void combiningMarksFormSingleGraphemes() {
        // e + combining acute = one grapheme
        String eAcute = "e\u0301";
        assertEquals(1, GraphemeCounter.count(eAcute));
        // a + multiple combining marks
        String stacked = "a\u0302\u0301";
        assertEquals(1, GraphemeCounter.count(stacked));
        assertEquals(2, GraphemeCounter.count(eAcute + "b"));
    }

    @Test
    void zwjSequencesCountAsClusters() {
        String manTechnologist = "👨\u200D💻";
        assertEquals(1, GraphemeCounter.count(manTechnologist));
        String womanAstronaut = "👩\u200D🚀";
        assertEquals(1, GraphemeCounter.count(womanAstronaut));
        assertEquals(2, GraphemeCounter.count(manTechnologist + womanAstronaut));
    }

    @Test
    void rejectsBidiControlsAndInvalidControlCharacters() {
        assertThrows(IllegalArgumentException.class, () -> GraphemeCounter.count("ok\u202Eevil"));
        assertThrows(IllegalArgumentException.class, () -> GraphemeCounter.count("\u200Fname"));
        assertThrows(IllegalArgumentException.class, () -> GraphemeCounter.count("\u2066x"));
        assertThrows(IllegalArgumentException.class, () -> GraphemeCounter.count("a\nb"));
        assertThrows(IllegalArgumentException.class, () -> GraphemeCounter.count("a\0b"));
        assertThrows(IllegalArgumentException.class, () -> GraphemeCounter.count("a\u0007b"));
        assertFalse(GraphemeCounter.isSafeText("alias\u202A"));
        assertTrue(GraphemeCounter.isDisallowed(0x202E));
        assertFalse(GraphemeCounter.isDisallowed('م'));
    }

    @Test
    void requireWithinEnforcesBounds() {
        assertThrows(IllegalArgumentException.class, () -> GraphemeCounter.requireWithin("ab", 3, 30));
        assertThrows(
                IllegalArgumentException.class,
                () -> GraphemeCounter.requireWithin("a".repeat(31), 3, 30));
        assertEquals(4, GraphemeCounter.requireWithin("test", 3, 30));
    }
}
