package com.minduel.safety.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("1372 ReportReason")
final class ReportReasonTest {

    @Test
    void definesAllApprovedStableCodes() {
        Set<String> codes = Arrays.stream(ReportReason.values())
                .map(ReportReason::code)
                .collect(Collectors.toSet());
        assertEquals(
                Set.of(
                        "HARASSMENT",
                        "HATE",
                        "THREAT",
                        "SEXUAL_CONTENT",
                        "PERSONAL_DATA",
                        "SPAM",
                        "IMPERSONATION",
                        "SELF_HARM_RISK",
                        "ILLEGAL_ACTIVITY",
                        "OTHER"),
                codes);
        assertEquals(10, ReportReason.values().length);
    }

    @ParameterizedTest
    @EnumSource(ReportReason.class)
    void localisesSeparatelyInEnglishAndArabicKeys(ReportReason reason) {
        assertTrue(reason.englishLocalisationKey().startsWith("safety.report.reason.en."));
        assertTrue(reason.arabicLocalisationKey().startsWith("safety.report.reason.ar."));
        assertEquals(
                reason.localisationSlug(),
                reason.englishLocalisationKey().substring("safety.report.reason.en.".length()));
        assertEquals(
                reason.localisationSlug(),
                reason.arabicLocalisationKey().substring("safety.report.reason.ar.".length()));
        assertFalse(reason.englishLocalisationKey().equals(reason.arabicLocalisationKey()));
    }

    @Test
    void parsesCodesCaseInsensitivelyAndRejectsUnknown() {
        assertEquals(ReportReason.HARASSMENT, ReportReason.fromCode("harassment"));
        assertEquals(ReportReason.SELF_HARM_RISK, ReportReason.fromCode(" SELF_HARM_RISK "));
        assertTrue(ReportReason.isApproved("SPAM"));
        assertFalse(ReportReason.isApproved("ABUSE"));
        assertThrows(IllegalArgumentException.class, () -> ReportReason.fromCode("ABUSE"));
        assertThrows(IllegalArgumentException.class, () -> ReportReason.fromCode(""));
    }
}
