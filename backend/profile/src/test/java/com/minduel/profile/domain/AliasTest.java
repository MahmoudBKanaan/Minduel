package com.minduel.profile.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class AliasTest {

    @Test
    void constructsOnlyThroughValidatorWithDisplayAndCanonicalForms() {
        Alias alias = Alias.Validator.validate("  Minduel   Player ");
        assertEquals("Minduel Player", alias.display());
        assertEquals("minduel player", alias.canonical());
        assertEquals(alias, Alias.of("Minduel Player"));
        assertTrue(alias.graphemeCount() >= Alias.MIN_GRAPHEMES);
        assertTrue(alias.graphemeCount() <= Alias.MAX_GRAPHEMES);
    }

    @Test
    void enforcesThreeToThirtyGraphemeClusters() {
        assertThrows(IllegalArgumentException.class, () -> Alias.of("ab"));
        assertThrows(IllegalArgumentException.class, () -> Alias.of("a".repeat(31)));
        assertEquals(3, Alias.of("abc").graphemeCount());
        assertEquals(30, Alias.of("a".repeat(30)).graphemeCount());
        // Emoji is one grapheme cluster.
        Alias emoji = Alias.of("ab😀");
        assertEquals(3, emoji.graphemeCount());
    }

    @Test
    void rejectsContactDetailsAndBidiControls() {
        assertThrows(IllegalArgumentException.class, () -> Alias.of("user@email.com"));
        assertThrows(IllegalArgumentException.class, () -> Alias.of("https://evil.example"));
        assertThrows(IllegalArgumentException.class, () -> Alias.of("ok\u202Eevil"));
        assertFalse(Alias.Validator.isValid("ab"));
        assertTrue(Alias.Validator.isValid("Valid Name"));
    }

    @Test
    void equalityIsByCanonicalForm() {
        assertEquals(Alias.of("Alice"), Alias.of("alice"));
        assertEquals(Alias.of("Alice").hashCode(), Alias.of("ALICE").hashCode());
    }
}
