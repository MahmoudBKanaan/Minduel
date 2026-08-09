package com.minduel.catalogue.infrastructure.importer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.CompetitionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.QuestionRow;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CatalogueImportValidatorTest {

    @Test
    void acceptsMinimalValidDocument() {
        assertDoesNotThrow(() -> CatalogueImportValidator.validate(valid()));
    }

    @Test
    void rejectsInvalidVectorLanguageAndHash() {
        CompetitionRow bad = new CompetitionRow(
                "c1", "de", "MEDIUM", 10, "STANDARD", "t", "d", List.of(), List.of(), List.of(0.0, 1.0), "not-hash");
        List<String> errors = CatalogueImportValidator.collectErrors(new CatalogueImportDocument(
                "1.0",
                "label",
                "lic",
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                List.of(bad),
                List.of()));
        assertTrue(errors.stream().anyMatch(e -> e.contains("language")));
        assertTrue(errors.stream().anyMatch(e -> e.contains("32")));
        assertTrue(errors.stream().anyMatch(e -> e.contains("SHA-256") || e.contains("contentHash")));
    }

    private static CatalogueImportDocument valid() {
        UUID author = UUID.randomUUID();
        UUID reviewer = UUID.randomUUID();
        List<Double> vector = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            vector.add(0.0);
        }
        return new CatalogueImportDocument(
                "1.0",
                "label",
                "lic",
                author.toString(),
                reviewer.toString(),
                List.of(new CompetitionRow(
                        "c1",
                        "en",
                        "MEDIUM",
                        10,
                        "STANDARD",
                        "Title",
                        "Description",
                        List.of(),
                        List.of(),
                        vector,
                        "a".repeat(64))),
                validQuestions());
    }

    private static List<QuestionRow> validQuestions() {
        List<QuestionRow> questions = new ArrayList<>();
        for (String language : List.of("en", "ar")) {
            for (int index = 0; index < CatalogueImportValidator.MIN_BATTLE_QUESTIONS_PER_LANGUAGE; index++) {
                questions.add(new QuestionRow(
                        language + "-q" + index,
                        language,
                        language.equals("ar") ? "نص" : "Question",
                        language.equals("ar") ? "إرشاد" : "Guidance",
                        List.of("t"),
                        "EASY",
                        "STANDARD",
                        "src",
                        "lic",
                        null,
                        true,
                        "b".repeat(64)));
            }
        }
        return questions;
    }
}
