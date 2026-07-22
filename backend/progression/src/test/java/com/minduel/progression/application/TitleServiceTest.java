package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.progression.application.TitleService.ResolvedTitle;
import com.minduel.progression.domain.Experience;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("1327 TitleService")
final class TitleServiceTest {
    private final TitleService titles = new TitleService();

    @ParameterizedTest
    @CsvSource({
        "0.00,0,STARTER,progression.title.en.starter,progression.title.ar.starter",
        "99.99,0,STARTER,progression.title.en.starter,progression.title.ar.starter",
        "100.00,1,EXPLORER,progression.title.en.explorer,progression.title.ar.explorer",
        "250.00,2,CONVERSATIONALIST,progression.title.en.conversationalist,progression.title.ar.conversationalist",
        "700.00,7,EXPERT_PLAYER,progression.title.en.expert.player,progression.title.ar.expert.player",
        "900.00,9,MASTER_PLAYER,progression.title.en.master.player,progression.title.ar.master.player",
        "1000.00,9,MASTER_PLAYER,progression.title.en.master.player,progression.title.ar.master.player"
    })
    void computesIndexAndEnglishArabicKeys(
            String total, int index, String stable, String enKey, String arKey) {
        ResolvedTitle resolved = titles.resolve(Experience.of(total));
        assertEquals(index, resolved.index());
        assertEquals(stable, resolved.stableKey());
        assertEquals(enKey, resolved.englishLocalisationKey());
        assertEquals(arKey, resolved.arabicLocalisationKey());
        assertEquals(index, titles.titleIndex(Experience.of(total)));
    }

    @Test
    void formulaIsMinFloorTotalOver100AndNine() {
        assertEquals(0, titles.titleIndex(Experience.of("99.99")));
        assertEquals(1, titles.titleIndex(Experience.of("100.00")));
        assertEquals(9, titles.titleIndex(Experience.of("999.99")));
        assertEquals(9, titles.titleIndex(Experience.of("1000.00")));
    }

    @Test
    void eventTitleKeyIsWireSafe() {
        String key = titles.eventTitleKey(Experience.of("100.00"));
        assertEquals("progression.title.explorer", key);
        assertTrue(key.matches("^[a-z][a-z0-9]*(?:[._-][a-z0-9]+)*$"));
    }
}
