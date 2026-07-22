package com.minduel.progression.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Contract tests for progression title seed content (tickets 1328–1346).
 *
 * <p>Asserts SQL seed + classpath catalogue define bands 0..9 with English labels, Arabic labels,
 * and PENDING professional review for Arabic copy.
 */
@DisplayName("1328–1346 progression title seed contract")
final class ProgressionTitleSeedContractTest {

    @Test
    void sqlSeedDefinesTitlesZeroThroughThree() throws IOException {
        String sql = readMigration("V085__seed_progression_titles_0_3.sql");
        assertTrue(sql.contains("'STARTER'"));
        assertTrue(sql.contains("'EXPLORER'"));
        assertTrue(sql.contains("'CONVERSATIONALIST'"));
        assertTrue(sql.contains("'CHALLENGER'"));
        assertTrue(sql.contains("0.00"));
        assertTrue(sql.contains("99.99"));
        assertTrue(sql.contains("100.00"));
        assertTrue(sql.contains("199.99"));
        assertTrue(sql.contains("200.00"));
        assertTrue(sql.contains("299.99"));
        assertTrue(sql.contains("300.00"));
        assertTrue(sql.contains("399.99"));
        assertTrue(sql.contains("'Starter'"));
        assertTrue(sql.contains("'Explorer'"));
        assertTrue(sql.contains("'Conversationalist'"));
        assertTrue(sql.contains("'Challenger'"));
        assertTrue(sql.contains("مبتدئ"));
        assertTrue(sql.contains("مستكشف"));
        assertTrue(sql.contains("محاور"));
        assertTrue(sql.contains("متحدٍ"));
        assertTrue(sql.contains("progression.title.en.starter"));
        assertTrue(sql.contains("progression.title.ar.starter"));
        assertTrue(sql.contains("progression.title.en.explorer"));
        assertTrue(sql.contains("progression.title.ar.explorer"));
        assertTrue(sql.contains("progression.title.en.conversationalist"));
        assertTrue(sql.contains("progression.title.ar.conversationalist"));
        assertTrue(sql.contains("progression.title.en.challenger"));
        assertTrue(sql.contains("progression.title.ar.challenger"));
        assertTrue(sql.contains("PENDING_PROFESSIONAL_REVIEW"));
    }

    @Test
    void sqlSeedDefinesTitlesFourThroughSix() throws IOException {
        String sql = readMigration("V086__seed_progression_titles_4_6.sql");
        assertTrue(sql.contains("'THINKER'"));
        assertTrue(sql.contains("'STRATEGIST'"));
        assertTrue(sql.contains("'SCHOLAR'"));
        assertTrue(sql.contains("400.00"));
        assertTrue(sql.contains("499.99"));
        assertTrue(sql.contains("500.00"));
        assertTrue(sql.contains("599.99"));
        assertTrue(sql.contains("600.00"));
        assertTrue(sql.contains("699.99"));
        assertTrue(sql.contains("'Thinker'"));
        assertTrue(sql.contains("'Strategist'"));
        assertTrue(sql.contains("'Scholar'"));
        assertTrue(sql.contains("مفكر"));
        assertTrue(sql.contains("استراتيجي"));
        assertTrue(sql.contains("باحث"));
        assertTrue(sql.contains("progression.title.en.thinker"));
        assertTrue(sql.contains("progression.title.ar.thinker"));
        assertTrue(sql.contains("progression.title.en.strategist"));
        assertTrue(sql.contains("progression.title.ar.strategist"));
        assertTrue(sql.contains("progression.title.en.scholar"));
        assertTrue(sql.contains("progression.title.ar.scholar"));
        assertTrue(sql.contains("PENDING_PROFESSIONAL_REVIEW"));
    }

    @Test
    void sqlSeedDefinesTitlesSevenThroughNine() throws IOException {
        String sql = readMigration("V087__seed_progression_titles_7_9.sql");
        assertTrue(sql.contains("'EXPERT_PLAYER'"));
        assertTrue(sql.contains("'CHAMPION'"));
        assertTrue(sql.contains("'MASTER_PLAYER'"));
        assertTrue(sql.contains("700.00"));
        assertTrue(sql.contains("799.99"));
        assertTrue(sql.contains("800.00"));
        assertTrue(sql.contains("899.99"));
        assertTrue(sql.contains("900.00"));
        assertTrue(sql.contains("1000.00"));
        assertTrue(sql.contains("'Expert Player'"));
        assertTrue(sql.contains("'Champion'"));
        assertTrue(sql.contains("'Master Player'"));
        assertTrue(sql.contains("لاعب خبير"));
        assertTrue(sql.contains("بطل"));
        assertTrue(sql.contains("اللاعب المتمكن"));
        assertTrue(sql.contains("progression.title.en.expert.player"));
        assertTrue(sql.contains("progression.title.ar.expert.player"));
        assertTrue(sql.contains("progression.title.en.champion"));
        assertTrue(sql.contains("progression.title.ar.champion"));
        assertTrue(sql.contains("progression.title.en.master.player"));
        assertTrue(sql.contains("progression.title.ar.master.player"));
        assertTrue(sql.contains("PENDING_PROFESSIONAL_REVIEW"));
    }

    @Test
    void classpathJsonSeedMatchesKbBandsAndPendingArabicReview() throws IOException {
        String json = readClasspath("i18n/progression-titles.json");
        assertTrue(json.contains("\"arabicCopyStatus\": \"PENDING_PROFESSIONAL_REVIEW\""));
        assertTrue(json.contains("\"titleIndex\": 0"));
        assertTrue(json.contains("\"titleIndex\": 1"));
        assertTrue(json.contains("\"titleIndex\": 2"));
        assertTrue(json.contains("\"titleIndex\": 3"));
        assertTrue(json.contains("\"titleIndex\": 4"));
        assertTrue(json.contains("\"titleIndex\": 5"));
        assertTrue(json.contains("\"titleIndex\": 6"));
        assertTrue(json.contains("\"titleIndex\": 7"));
        assertTrue(json.contains("\"titleIndex\": 8"));
        assertTrue(json.contains("\"titleIndex\": 9"));
        assertTrue(json.contains("\"englishLabel\": \"Starter\""));
        assertTrue(json.contains("\"englishLabel\": \"Explorer\""));
        assertTrue(json.contains("\"englishLabel\": \"Conversationalist\""));
        assertTrue(json.contains("\"englishLabel\": \"Challenger\""));
        assertTrue(json.contains("\"englishLabel\": \"Thinker\""));
        assertTrue(json.contains("\"englishLabel\": \"Strategist\""));
        assertTrue(json.contains("\"englishLabel\": \"Scholar\""));
        assertTrue(json.contains("\"englishLabel\": \"Expert Player\""));
        assertTrue(json.contains("\"englishLabel\": \"Champion\""));
        assertTrue(json.contains("\"englishLabel\": \"Master Player\""));
        assertTrue(json.contains("\"arabicLabel\": \"مبتدئ\""));
        assertTrue(json.contains("\"arabicLabel\": \"مستكشف\""));
        assertTrue(json.contains("\"arabicLabel\": \"محاور\""));
        assertTrue(json.contains("\"arabicLabel\": \"متحدٍ\""));
        assertTrue(json.contains("\"arabicLabel\": \"مفكر\""));
        assertTrue(json.contains("\"arabicLabel\": \"استراتيجي\""));
        assertTrue(json.contains("\"arabicLabel\": \"باحث\""));
        assertTrue(json.contains("\"arabicLabel\": \"لاعب خبير\""));
        assertTrue(json.contains("\"arabicLabel\": \"بطل\""));
        assertTrue(json.contains("\"arabicLabel\": \"اللاعب المتمكن\""));
        assertTrue(json.contains("progression.title.en.starter"));
        assertTrue(json.contains("progression.title.ar.challenger"));
        assertTrue(json.contains("progression.title.en.thinker"));
        assertTrue(json.contains("progression.title.ar.scholar"));
        assertTrue(json.contains("progression.title.en.expert.player"));
        assertTrue(json.contains("progression.title.ar.master.player"));
    }

    @Test
    void catalogueTableMigrationDefinesPendingArabicReviewStatus() throws IOException {
        String ddl = readMigration("V084__create_progression_title.sql");
        assertTrue(ddl.contains("CREATE TABLE minduel.progression_title"));
        assertTrue(ddl.contains("PENDING_PROFESSIONAL_REVIEW"));
        assertTrue(ddl.contains("PROFESSIONALLY_REVIEWED"));
        assertEquals(true, ddl.contains("localisation_key_en"));
        assertEquals(true, ddl.contains("localisation_key_ar"));
    }

    private static String readMigration(String fileName) throws IOException {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 8 && current != null; i++) {
            Path candidate = current.resolve(
                    "src/main/resources/db/migration/" + fileName);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            candidate = current.resolve(
                    "backend/progression/src/main/resources/db/migration/" + fileName);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            candidate = current.resolve(
                    "progression/src/main/resources/db/migration/" + fileName);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            current = current.getParent();
        }
        // classpath fallback when tests run from module target
        try (InputStream in = ProgressionTitleSeedContractTest.class
                .getClassLoader()
                .getResourceAsStream("db/migration/" + fileName)) {
            if (in != null) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        throw new IOException("migration not found: " + fileName);
    }

    private static String readClasspath(String resource) throws IOException {
        try (InputStream in = ProgressionTitleSeedContractTest.class
                .getClassLoader()
                .getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("classpath resource missing: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
