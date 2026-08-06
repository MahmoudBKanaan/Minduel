package com.minduel.common.language;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Ticket 2326 — immutable language on bound entities. */
class LanguageBoundRecordTest {

    @Test
    void bindsLanguageToEntityTypes() {
        UUID id = UUID.randomUUID();
        LanguageBoundRecord battle = LanguageBoundRecord.of(LanguageBoundEntityType.BATTLE, id, "ar");
        assertEquals("ar", battle.language().value());
        assertEquals(LanguageBoundEntityType.BATTLE, battle.entityType());
        // same language is idempotent
        assertEquals(battle, battle.withLanguage(LanguageCode.ar()));
    }

    @Test
    void rejectsLanguageMutation() {
        LanguageBoundRecord match =
                LanguageBoundRecord.of(LanguageBoundEntityType.MATCH_RESERVATION, UUID.randomUUID(), "en");
        assertThrows(IllegalStateException.class, () -> match.withLanguage(LanguageCode.ar()));
    }

    @Test
    void allRequiredEntityTypesAreListed() {
        assertEquals(6, LanguageBoundEntityType.values().length);
    }
}
