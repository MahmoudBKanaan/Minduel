package com.minduel.common.language;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.common.error.DomainException;
import org.junit.jupiter.api.Test;

/**
 * Ticket 2352 — queue, match, battle and served content: exactly one language; reject mixed mutation.
 */
class SingleLanguageRecordGuardTest {

    @Test
    void acceptsSingleLanguageOnAllRecordTypes() {
        for (String entity : new String[] {
            "queue_partition", "match_reservation", "battle", "competition_version", "question_version"
        }) {
            assertDoesNotThrow(() -> SingleLanguageRecordGuard.assertRecordLanguage(entity, "en"));
            assertDoesNotThrow(() -> SingleLanguageRecordGuard.assertRecordLanguage(entity, "ar"));
        }
        assertEquals("en", SingleLanguageRecordGuard.requireExactlyOne("en").value());
    }

    @Test
    void rejectsUnsupportedAndMixedMutation() {
        assertThrows(IllegalArgumentException.class, () -> SingleLanguageRecordGuard.requireExactlyOne("fr"));
        assertThrows(IllegalArgumentException.class, () -> SingleLanguageRecordGuard.requireExactlyOne("en-US"));
        assertDoesNotThrow(() -> SingleLanguageRecordGuard.rejectMixedMutation("en", "en"));
        assertThrows(DomainException.class, () -> SingleLanguageRecordGuard.rejectMixedMutation("en", "ar"));
        assertThrows(
                DomainException.class, () -> SingleLanguageRecordGuard.assertServedContentMatchesSession("ar", "en"));
    }

    @Test
    void languageBoundEntityTypesRemainSingleLanguage() {
        for (LanguageBoundEntityType type : LanguageBoundEntityType.values()) {
            LanguageBoundRecord record = LanguageBoundRecord.of(type, java.util.UUID.randomUUID(), "ar");
            assertEquals("ar", record.language().value());
            assertThrows(IllegalStateException.class, () -> record.withLanguage(LanguageCode.en()));
        }
    }
}
