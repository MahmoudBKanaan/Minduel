package com.minduel.profile.infrastructure.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.domain.validation.AliasValidator;
import org.junit.jupiter.api.Test;

final class AliasValidatorTest {

    @Test
    void acceptsValidAliases() {
        assertEquals("Curious Player", AliasValidator.requireValid("  Curious   Player "));
        assertTrue(AliasValidator.isValid("أبجد"));
        assertTrue(AliasValidator.isValid("Player_01"));
    }

    @Test
    void rejectsContactDetailsUrlsAndHandles() {
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("user@mail.com"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("https://evil.example"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("www.example.com"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("@socialhandle"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("ping me on telegram"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("+15551234567"));
    }

    @Test
    void rejectsProhibitedTermsAndControlBidi() {
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("admin"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("Minduel"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("Official Support"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("ok\u202Eevil"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("name\u200F"));
        assertFalse(AliasValidator.isValid("moderator"));
    }

    @Test
    void rejectsUnsafeMixedScriptImpersonation() {
        // Latin 'a' + Cyrillic 'а' (U+0430) lookalike mix.
        String mixed = "p" + "\u0430" + "ypal";
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid(mixed));
        // Pure Arabic remains valid when long enough (3+ graphemes).
        assertTrue(AliasValidator.isValid("لاعب"));
    }

    @Test
    void enforcesGraphemeBounds() {
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("ab"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("a".repeat(31)));
        assertEquals(3, AliasValidator.requireValid("abc").length());
    }

    @Test
    void toCanonicalLowercasesDisplay() {
        assertEquals("alice", AliasValidator.toCanonical("Alice"));
    }
}
