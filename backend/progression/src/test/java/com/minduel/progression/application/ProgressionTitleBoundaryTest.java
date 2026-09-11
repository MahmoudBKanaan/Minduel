package com.minduel.progression.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.minduel.progression.application.TitleService.ResolvedTitle;
import com.minduel.progression.domain.Experience;
import com.minduel.progression.domain.ProgressionTitle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Boundary tests for seeded progression titles 0..9 (tickets 1329–1347).
 *
 * <p>Verifies {@code min(floor(total/100),9)} edges and exact English/Arabic localisation keys.
 */
@DisplayName("1329–1347 progression title band boundaries")
final class ProgressionTitleBoundaryTest {
    private final TitleService titles = new TitleService();

    @Nested
    @DisplayName("1329 index 0 Starter at 0.00 and 99.99")
    class Index0Starter {
        @Test
        void atZeroPointZeroZero() {
            assertBand(
                    "0.00",
                    0,
                    ProgressionTitle.STARTER,
                    "progression.title.en.starter",
                    "progression.title.ar.starter");
        }

        @Test
        void atNinetyNinePointNinetyNine() {
            assertBand(
                    "99.99",
                    0,
                    ProgressionTitle.STARTER,
                    "progression.title.en.starter",
                    "progression.title.ar.starter");
        }
    }

    @Nested
    @DisplayName("1331 index 1 Explorer at 100.00 and 199.99")
    class Index1Explorer {
        @Test
        void atOneHundredPointZeroZero() {
            assertBand(
                    "100.00",
                    1,
                    ProgressionTitle.EXPLORER,
                    "progression.title.en.explorer",
                    "progression.title.ar.explorer");
        }

        @Test
        void atOneHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "199.99",
                    1,
                    ProgressionTitle.EXPLORER,
                    "progression.title.en.explorer",
                    "progression.title.ar.explorer");
        }
    }

    @Nested
    @DisplayName("1333 index 2 Conversationalist at 200.00 and 299.99")
    class Index2Conversationalist {
        @Test
        void atTwoHundredPointZeroZero() {
            assertBand(
                    "200.00",
                    2,
                    ProgressionTitle.CONVERSATIONALIST,
                    "progression.title.en.conversationalist",
                    "progression.title.ar.conversationalist");
        }

        @Test
        void atTwoHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "299.99",
                    2,
                    ProgressionTitle.CONVERSATIONALIST,
                    "progression.title.en.conversationalist",
                    "progression.title.ar.conversationalist");
        }
    }

    @Nested
    @DisplayName("1335 index 3 Challenger at 300.00 and 399.99")
    class Index3Challenger {
        @Test
        void atThreeHundredPointZeroZero() {
            assertBand(
                    "300.00",
                    3,
                    ProgressionTitle.CHALLENGER,
                    "progression.title.en.challenger",
                    "progression.title.ar.challenger");
        }

        @Test
        void atThreeHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "399.99",
                    3,
                    ProgressionTitle.CHALLENGER,
                    "progression.title.en.challenger",
                    "progression.title.ar.challenger");
        }
    }

    @Nested
    @DisplayName("1337 index 4 Thinker at 400.00 and 499.99")
    class Index4Thinker {
        @Test
        void atFourHundredPointZeroZero() {
            assertBand(
                    "400.00",
                    4,
                    ProgressionTitle.THINKER,
                    "progression.title.en.thinker",
                    "progression.title.ar.thinker");
        }

        @Test
        void atFourHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "499.99",
                    4,
                    ProgressionTitle.THINKER,
                    "progression.title.en.thinker",
                    "progression.title.ar.thinker");
        }
    }

    @Nested
    @DisplayName("1339 index 5 Strategist at 500.00 and 599.99")
    class Index5Strategist {
        @Test
        void atFiveHundredPointZeroZero() {
            assertBand(
                    "500.00",
                    5,
                    ProgressionTitle.STRATEGIST,
                    "progression.title.en.strategist",
                    "progression.title.ar.strategist");
        }

        @Test
        void atFiveHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "599.99",
                    5,
                    ProgressionTitle.STRATEGIST,
                    "progression.title.en.strategist",
                    "progression.title.ar.strategist");
        }
    }

    @Nested
    @DisplayName("1341 index 6 Scholar at 600.00 and 699.99")
    class Index6Scholar {
        @Test
        void atSixHundredPointZeroZero() {
            assertBand(
                    "600.00",
                    6,
                    ProgressionTitle.SCHOLAR,
                    "progression.title.en.scholar",
                    "progression.title.ar.scholar");
        }

        @Test
        void atSixHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "699.99",
                    6,
                    ProgressionTitle.SCHOLAR,
                    "progression.title.en.scholar",
                    "progression.title.ar.scholar");
        }
    }

    @Nested
    @DisplayName("1343 index 7 Expert Player at 700.00 and 799.99")
    class Index7ExpertPlayer {
        @Test
        void atSevenHundredPointZeroZero() {
            assertBand(
                    "700.00",
                    7,
                    ProgressionTitle.EXPERT_PLAYER,
                    "progression.title.en.expert.player",
                    "progression.title.ar.expert.player");
        }

        @Test
        void atSevenHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "799.99",
                    7,
                    ProgressionTitle.EXPERT_PLAYER,
                    "progression.title.en.expert.player",
                    "progression.title.ar.expert.player");
        }
    }

    @Nested
    @DisplayName("1345 index 8 Champion at 800.00 and 899.99")
    class Index8Champion {
        @Test
        void atEightHundredPointZeroZero() {
            assertBand(
                    "800.00",
                    8,
                    ProgressionTitle.CHAMPION,
                    "progression.title.en.champion",
                    "progression.title.ar.champion");
        }

        @Test
        void atEightHundredNinetyNinePointNinetyNine() {
            assertBand(
                    "899.99",
                    8,
                    ProgressionTitle.CHAMPION,
                    "progression.title.en.champion",
                    "progression.title.ar.champion");
        }
    }

    @Nested
    @DisplayName("1347 index 9 Master Player at 900.00 and 1000.00")
    class Index9MasterPlayer {
        @Test
        void atNineHundredPointZeroZero() {
            assertBand(
                    "900.00",
                    9,
                    ProgressionTitle.MASTER_PLAYER,
                    "progression.title.en.master.player",
                    "progression.title.ar.master.player");
        }

        @Test
        void atOneThousandPointZeroZero() {
            assertBand(
                    "1000.00",
                    9,
                    ProgressionTitle.MASTER_PLAYER,
                    "progression.title.en.master.player",
                    "progression.title.ar.master.player");
        }
    }

    private void assertBand(
            String total,
            int expectedIndex,
            ProgressionTitle expectedTitle,
            String expectedEnKey,
            String expectedArKey) {
        Experience experience = Experience.of(total);
        assertEquals(expectedIndex, titles.titleIndex(experience));
        assertEquals(expectedTitle, ProgressionTitle.fromTotalExperience(experience));
        assertEquals(expectedIndex, expectedTitle.index());

        ResolvedTitle resolved = titles.resolve(experience);
        assertEquals(expectedIndex, resolved.index());
        assertEquals(expectedTitle.stableKey(), resolved.stableKey());
        assertEquals(expectedEnKey, resolved.englishLocalisationKey());
        assertEquals(expectedArKey, resolved.arabicLocalisationKey());

        String slug =
                expectedTitle.stableKey().toLowerCase(java.util.Locale.ROOT).replace('_', '.');
        assertEquals(TitleService.EN_KEY_PREFIX + slug, resolved.englishLocalisationKey());
        assertEquals(TitleService.AR_KEY_PREFIX + slug, resolved.arabicLocalisationKey());
    }
}
