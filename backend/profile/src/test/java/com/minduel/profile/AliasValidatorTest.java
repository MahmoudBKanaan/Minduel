package com.minduel.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.validation.GraphemeCounter;
import com.minduel.profile.domain.Alias;
import com.minduel.profile.infrastructure.validation.AliasValidator;
import org.junit.jupiter.api.Test;

/**
 * Alias validation coverage: Arabic/English letters, emoji policy, grapheme boundaries,
 * email/phone/URL/handle detection, bidi and confusable mixed-script cases (KB VAL alias).
 */
final class AliasValidatorTest {

    @Test
    void acceptsArabicAndEnglishLetters() {
        assertEquals("Hello Player", AliasValidator.requireValid("  Hello   Player "));
        assertTrue(AliasValidator.isValid("لاعب_01"));
        assertTrue(AliasValidator.isValid("مرحبا"));
        assertTrue(AliasValidator.isValid("CaféUser"));
        assertEquals("مرحبا", Alias.of("مرحبا").display());
        assertEquals("hello player", AliasValidator.toCanonical("Hello Player"));
    }

    @Test
    void emojiPolicyCountsAsGraphemeClustersAndIsPermittedWhenLengthOk() {
        // Emoji is one extended grapheme cluster under ICU; three clusters total for "ab😀".
        assertEquals(1, GraphemeCounter.count("😀"));
        assertEquals(3, GraphemeCounter.count("ab😀"));
        Alias withEmoji = Alias.of("ab😀");
        assertEquals(3, withEmoji.graphemeCount());
        // Over max when 31 emoji clusters.
        String many = "😀".repeat(31);
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid(many));
        assertTrue(AliasValidator.isValid("😀😀😀"));
    }

    @Test
    void enforcesGraphemeBoundariesThreeToThirty() {
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("ab"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("a".repeat(31)));
        assertEquals(3, Alias.of("abc").graphemeCount());
        assertEquals(30, Alias.of("a".repeat(30)).graphemeCount());
        // Arabic three graphemes.
        assertTrue(AliasValidator.isValid("أبج"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("أب"));
    }

    @Test
    void detectsEmailPhoneUrlAndHandle() {
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("user@mail.com"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("Name user@x.co ok"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("+15551234567"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("call 555-123-4567 me"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("https://evil.example"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("www.example.com"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("@socialhandle"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("find me @handlex"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("t.me/channelx"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("ping telegram now"));
        assertFalse(AliasValidator.isValid("discord.gg/room"));
    }

    @Test
    void rejectsBidiAndControlCharacters() {
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("ok\u202Eevil"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("name\u200F"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("a\u2066b"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("a\nb"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("a\0b"));
        assertFalse(GraphemeCounter.isSafeText("alias\u202A"));
    }

    @Test
    void rejectsConfusableMixedScriptImpersonation() {
        // Latin + Cyrillic lookalike (Cyrillic а U+0430).
        String mixed = "p" + "\u0430" + "ypal";
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid(mixed));
        // Latin + Greek.
        String greekMix = "A" + "\u03B1" + "lpha";
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid(greekMix));
        // Pure scripts remain valid.
        assertTrue(AliasValidator.isValid("Игрок"));
        assertTrue(AliasValidator.isValid("παίκτης"));
        assertTrue(AliasValidator.isValid("PlayerOne"));
    }

    @Test
    void rejectsProhibitedExactAndTokenTerms() {
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("admin"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("Minduel"));
        assertThrows(IllegalArgumentException.class, () -> AliasValidator.requireValid("Official Support"));
        assertFalse(AliasValidator.isValid("moderator"));
    }
}
