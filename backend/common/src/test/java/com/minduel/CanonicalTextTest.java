package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.minduel.common.validation.CanonicalText;
import com.minduel.common.validation.CanonicalText.FieldPolicy;
import org.junit.jupiter.api.Test;

class CanonicalTextTest {

    @Test
    void aliasTrimsNfkcAndCollapsesWhitespace() {
        // Latin capital I with dot above (İ) compatibility — NFKC applied
        assertEquals("A B", CanonicalText.alias("  A   \t  B  "));
        assertEquals("Cool Alias", CanonicalText.alias("  Cool   \t  Alias  "));
        // Ligature ﬁ → fi under NFKC, then spaces collapsed
        assertEquals("fi name", CanonicalText.alias("  \uFB01   name  "));
        assertEquals("player12", CanonicalText.apply(FieldPolicy.ALIAS, "  player12  "));
    }

    @Test
    void profileBioTrimsAndNfkcButDoesNotCollapseInternalWhitespace() {
        assertEquals("line1   line2", CanonicalText.profileBio("  line1   line2  "));
        assertEquals("fi", CanonicalText.profileBio("\uFB01"));
        assertNotEquals(
                CanonicalText.alias("  line1   line2  "),
                CanonicalText.profileBio("  line1   line2  "));
        assertEquals("line1 line2", CanonicalText.alias("  line1   line2  "));
    }

    @Test
    void searchQueryTrimsAndNfkcWithoutWhitespaceCollapse() {
        assertEquals("Cairo   museum", CanonicalText.searchQuery("  Cairo   museum  "));
        assertEquals("fi", CanonicalText.searchQuery("\uFB01"));
        assertEquals(
                "Cairo   museum",
                CanonicalText.apply(FieldPolicy.SEARCH_QUERY, "  Cairo   museum  "));
    }

    @Test
    void reportNoteTrimsAndNfkcWithoutWhitespaceCollapse() {
        assertEquals("harassment   details", CanonicalText.reportNote("  harassment   details  "));
        assertEquals("fi note", CanonicalText.reportNote("  \uFB01 note  "));
        assertEquals("a    b", CanonicalText.reportNote("a    b"));
        assertEquals("a b", CanonicalText.alias("a    b"));
        assertNotEquals(CanonicalText.alias("a    b"), CanonicalText.reportNote("a    b"));
    }

    @Test
    void nonePolicyIsIdentityAndNullSafe() {
        String raw = "  keep   as-is \uFB01 ";
        assertEquals(raw, CanonicalText.apply(FieldPolicy.NONE, raw));
        assertNull(CanonicalText.alias(null));
        assertNull(CanonicalText.profileBio(null));
        assertNull(CanonicalText.searchQuery(null));
        assertNull(CanonicalText.reportNote(null));
    }

    @Test
    void policyMatrixMatchesKbSection17_3() {
        // alias: trim + NFKC + collapse
        assertEquals("A B", CanonicalText.apply(FieldPolicy.ALIAS, "  A   B  "));
        // bio / search / report-note: trim + NFKC only (no collapse)
        assertEquals("A   B", CanonicalText.apply(FieldPolicy.PROFILE_BIO, "  A   B  "));
        assertEquals("A   B", CanonicalText.apply(FieldPolicy.SEARCH_QUERY, "  A   B  "));
        assertEquals("A   B", CanonicalText.apply(FieldPolicy.REPORT_NOTE, "  A   B  "));
        // enums / identifiers: no normalisation
        assertEquals("  en  ", CanonicalText.apply(FieldPolicy.NONE, "  en  "));
    }
}
