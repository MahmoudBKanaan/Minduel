package com.minduel.profile.infrastructure.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class ProfileTextValidatorTest {

    @Test
    void allowsEmptyAndShortSafeBio() {
        assertEquals("", ProfileTextValidator.requireValidBio(""));
        assertEquals("Hello world", ProfileTextValidator.requireValidBio("  Hello world  "));
        assertTrue(ProfileTextValidator.isValidBio("وصف قصير"));
    }

    @Test
    void enforcesZeroToThreeHundredGraphemes() {
        assertEquals(0, ProfileTextValidator.MIN_GRAPHEMES);
        assertEquals(300, ProfileTextValidator.MAX_GRAPHEMES);
        assertThrows(
                IllegalArgumentException.class, () -> ProfileTextValidator.requireValidBio("a".repeat(301)));
        assertEquals(300, ProfileTextValidator.requireValidBio("a".repeat(300)).length());
    }

    @Test
    void rejectsUrlsAndContactDetailsInVersion1() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ProfileTextValidator.requireValidBio("Visit https://example.com please"));
        assertThrows(
                IllegalArgumentException.class,
                () -> ProfileTextValidator.requireValidBio("mail me at user@example.com"));
        assertThrows(
                IllegalArgumentException.class, () -> ProfileTextValidator.requireValidBio("call +15551234567"));
        assertThrows(
                IllegalArgumentException.class, () -> ProfileTextValidator.requireValidBio("find me @handlexyz"));
        assertFalse(ProfileTextValidator.isValidBio("www.spam.example"));
    }

    @Test
    void rejectsUnsafeUnicodeControls() {
        assertThrows(
                IllegalArgumentException.class, () -> ProfileTextValidator.requireValidBio("hello\u202Eworld"));
        assertThrows(IllegalArgumentException.class, () -> ProfileTextValidator.requireValidBio("line\nbreak"));
    }

    @Test
    void optionalBioNullSafe() {
        assertEquals(null, ProfileTextValidator.requireValidOptionalBio(null));
        assertEquals("", ProfileTextValidator.requireValidOptionalBio("   "));
    }
}
