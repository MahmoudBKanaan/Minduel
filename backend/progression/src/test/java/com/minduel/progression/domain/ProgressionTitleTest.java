package com.minduel.progression.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("1320 ProgressionTitle catalogue")
final class ProgressionTitleTest {

    @Test
    void mapsIndexesZeroThroughNineToStableKeys() {
        assertEquals("STARTER", ProgressionTitle.fromIndex(0).stableKey());
        assertEquals("EXPLORER", ProgressionTitle.fromIndex(1).stableKey());
        assertEquals("CONVERSATIONALIST", ProgressionTitle.fromIndex(2).stableKey());
        assertEquals("CHALLENGER", ProgressionTitle.fromIndex(3).stableKey());
        assertEquals("THINKER", ProgressionTitle.fromIndex(4).stableKey());
        assertEquals("STRATEGIST", ProgressionTitle.fromIndex(5).stableKey());
        assertEquals("SCHOLAR", ProgressionTitle.fromIndex(6).stableKey());
        assertEquals("EXPERT_PLAYER", ProgressionTitle.fromIndex(7).stableKey());
        assertEquals("CHAMPION", ProgressionTitle.fromIndex(8).stableKey());
        assertEquals("MASTER_PLAYER", ProgressionTitle.fromIndex(9).stableKey());
        assertEquals(10, ProgressionTitle.values().length);
    }

    @ParameterizedTest
    @CsvSource({
        "0.00,STARTER",
        "99.99,STARTER",
        "100.00,EXPLORER",
        "199.99,EXPLORER",
        "200.00,CONVERSATIONALIST",
        "300.00,CHALLENGER",
        "400.00,THINKER",
        "500.00,STRATEGIST",
        "600.00,SCHOLAR",
        "700.00,EXPERT_PLAYER",
        "800.00,CHAMPION",
        "900.00,MASTER_PLAYER",
        "999.99,MASTER_PLAYER",
        "1000.00,MASTER_PLAYER"
    })
    void derivesTitleFromTotalExperience(String total, String expectedKey) {
        ProgressionTitle title = ProgressionTitle.fromTotalExperience(Experience.of(total));
        assertEquals(expectedKey, title.stableKey());
        assertEquals(ProgressionTitle.fromStableKey(expectedKey), title);
    }

    @ParameterizedTest
    @MethodSource("indexRoundTrip")
    void indexRoundTrip(int index, ProgressionTitle expected) {
        assertEquals(expected, ProgressionTitle.fromIndex(index));
        assertEquals(index, expected.index());
        assertEquals((short) index, expected.indexAsShort());
    }

    static Stream<Arguments> indexRoundTrip() {
        return Stream.of(ProgressionTitle.values()).map(t -> Arguments.of(t.index(), t));
    }

    @Test
    void rejectsInvalidIndexAndKey() {
        assertThrows(IllegalArgumentException.class, () -> ProgressionTitle.fromIndex(-1));
        assertThrows(IllegalArgumentException.class, () -> ProgressionTitle.fromIndex(10));
        assertThrows(IllegalArgumentException.class, () -> ProgressionTitle.fromStableKey("NOVICE"));
        assertThrows(
                IllegalArgumentException.class, () -> ProgressionTitle.fromTotalExperience(new BigDecimal("1000.01")));
    }

    @Test
    void floorDivisionFormulaMatchesKb() {
        // TitleIndex = min(floor(total/100), 9)
        assertEquals(
                0, ProgressionTitle.fromTotalExperience(Experience.of("99.99")).index());
        assertEquals(
                1, ProgressionTitle.fromTotalExperience(Experience.of("100.00")).index());
        assertEquals(
                9,
                ProgressionTitle.fromTotalExperience(Experience.of("1000.00")).index());
    }
}
