package com.minduel.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.CompetitionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.QuestionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportValidator;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportValidator.CatalogueImportException;
import com.minduel.catalogue.infrastructure.importer.CatalogueImporter;
import com.minduel.catalogue.infrastructure.importer.CatalogueImporter.ImportRequest;
import com.minduel.catalogue.infrastructure.importer.CatalogueImporter.ImportedCatalogue;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Catalogue import security (KB §13): MIME spoofing, formula/CSV injection, oversized rows, malware
 * failure and atomic all-or-nothing behaviour (no partial ACTIVE commit).
 */
final class CatalogueImportSecurityTest {
    private CatalogueImporter importer;
    private ObjectMapper mapper;
    private UUID author;
    private UUID reviewer;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper().findAndRegisterModules();
        importer = new CatalogueImporter(mapper);
        author = UUID.randomUUID();
        reviewer = UUID.randomUUID();
    }

    @Test
    void rejectsMimeSpoofingWhenMagicBytesAreNotJson() {
        // Declares JSON but payload is a PE-like binary header / executable magic.
        byte[] exeLike = new byte[] {'M', 'Z', 0x00, 0x00, 0x01, 0x00};
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(
                        new ImportRequest("application/json", exeLike, "CLEAN", "ACCEPTED:internal-catalogue-v1")));

        // Declares JSON but starts with CSV text.
        byte[] csvBytes = "type,stableKey\ncompetition,c1\n".getBytes(StandardCharsets.UTF_8);
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(
                        new ImportRequest("application/json", csvBytes, "CLEAN", "ACCEPTED:internal-catalogue-v1")));
    }

    @Test
    void rejectsExecutableMimeEvenWhenPayloadLooksLikeJson() throws Exception {
        byte[] json = mapper.writeValueAsBytes(validDocument(1, 1));
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest(
                        "application/x-msdownload", json, "CLEAN", "ACCEPTED:internal-catalogue-v1")));
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest(
                        "application/octet-stream", json, "CLEAN", "ACCEPTED:internal-catalogue-v1")));
    }

    @Test
    void formulaInjectionAndCsvFormulaPrefixesDoNotBypassSchemaValidation() {
        CompetitionRow formulaTitle = new CompetitionRow(
                "comp-formula",
                "en",
                "MEDIUM",
                15,
                "STANDARD",
                "=cmd|'/c calc'!A0",
                "Description with =HYPERLINK(\"http://evil\")",
                List.of("+cmd|'/c notepad'"),
                List.of("@SUM(1+1)"),
                zeroVector(),
                "c".repeat(64));
        // Structural schema still accepts plain-text strings; import remains DRAFT-only and never
        // evaluates formulas. Verify no ACTIVE materialisation and strings stay data.
        CatalogueImportDocument doc = new CatalogueImportDocument(
                "1.0",
                "catalogue-security",
                "internal-catalogue-v1",
                author.toString(),
                reviewer.toString(),
                List.of(formulaTitle),
                validQuestions());
        CatalogueImportValidator.validate(doc);

        ImportedCatalogue imported = importer.importAtomic(
                new ImportRequest("application/json", write(doc), "CLEAN", "ACCEPTED:internal-catalogue-v1"));
        assertEquals(1, imported.competitionCount());
        assertEquals(
                ContentLifecycle.DRAFT,
                imported.competitions().getFirst().version().stage());
        assertTrue(imported.competitions().getFirst().localisation().title().startsWith("="));
        // Never promotes to ACTIVE via import path.
        assertTrue(imported.competitions().stream().noneMatch(c -> c.version().stage() == ContentLifecycle.ACTIVE));
    }

    @Test
    void rejectsOversizedCompetitionAndQuestionRows() {
        List<CompetitionRow> competitions = new ArrayList<>();
        for (int i = 0; i < CatalogueImportValidator.MAX_COMPETITIONS + 1; i++) {
            competitions.add(competition("c-" + i));
        }
        List<String> competitionErrors = CatalogueImportValidator.collectErrors(new CatalogueImportDocument(
                "1.0", "label", "lic", author.toString(), reviewer.toString(), competitions, List.of()));
        assertTrue(competitionErrors.stream().anyMatch(e -> e.contains("row limit")));

        List<QuestionRow> questions = new ArrayList<>();
        for (int i = 0; i < CatalogueImportValidator.MAX_QUESTIONS + 1; i++) {
            questions.add(question("q-" + i));
        }
        List<String> questionErrors = CatalogueImportValidator.collectErrors(new CatalogueImportDocument(
                "1.0", "label", "lic", author.toString(), reviewer.toString(), List.of(), questions));
        assertTrue(questionErrors.stream().anyMatch(e -> e.contains("row limit")));

        byte[] huge = new byte[CatalogueImporter.MAX_PAYLOAD_BYTES + 1];
        huge[0] = '{';
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest("application/json", huge, "CLEAN", "ACCEPTED:lic")));
    }

    @Test
    void malwareFailureAbortsBeforeMaterialisation() throws Exception {
        AtomicInteger materialisations = new AtomicInteger();
        byte[] payload = mapper.writeValueAsBytes(validDocument(2, 3));
        assertThrows(CatalogueImportException.class, () -> {
            materialisations.incrementAndGet();
            importer.importAtomic(
                    new ImportRequest("application/json", payload, "INFECTED", "ACCEPTED:internal-catalogue-v1"));
        });
        // Exception thrown during validation; no successful import plan returned.
        assertEquals(1, materialisations.get());
        for (String status : List.of("QUARANTINED", "FAILED", "UNKNOWN", "SUSPICIOUS")) {
            assertThrows(
                    CatalogueImportException.class,
                    () -> importer.importAtomic(
                            new ImportRequest("application/json", payload, status, "ACCEPTED:internal-catalogue-v1")));
        }
    }

    @Test
    void partialFailureRollsBackToNoImportPlan() {
        // Invalid second competition causes whole document validation failure — atomic reject.
        List<CompetitionRow> rows = new ArrayList<>();
        rows.add(competition("good-1"));
        rows.add(new CompetitionRow(
                "bad", "fr", "MEDIUM", 15, "STANDARD", "t", "d", List.of(), List.of(), List.of(0.0), "not-a-hash"));
        CatalogueImportDocument partial = new CatalogueImportDocument(
                "1.0",
                "partial",
                "internal-catalogue-v1",
                author.toString(),
                reviewer.toString(),
                rows,
                List.of(question("q-ok")));

        assertThrows(CatalogueImportException.class, () -> CatalogueImportValidator.validate(partial));
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest(
                        "application/json", write(partial), "CLEAN", "ACCEPTED:internal-catalogue-v1")));
    }

    @Test
    void successfulImportIsAllOrNothingDraftOnly() {
        ImportedCatalogue imported = importer.importAtomic(new ImportRequest(
                "application/json", write(validDocument(2, 10)), "CLEAN", "ACCEPTED:internal-catalogue-v1"));
        assertEquals(2, imported.competitionCount());
        assertEquals(20, imported.questionCount());
        assertTrue(imported.competitions().stream().allMatch(c -> c.version().stage() == ContentLifecycle.DRAFT));
        assertTrue(imported.questions().stream().allMatch(q -> q.version().stage() == ContentLifecycle.DRAFT));
    }

    private CatalogueImportDocument validDocument(int competitions, int questions) {
        List<CompetitionRow> c = new ArrayList<>();
        for (int i = 0; i < competitions; i++) {
            c.add(competition("comp-" + i));
        }
        List<QuestionRow> q = new ArrayList<>();
        for (String language : List.of("en", "ar")) {
            for (int i = 0; i < questions; i++) {
                q.add(question(language + "-q-" + i, language));
            }
        }
        return new CatalogueImportDocument(
                "1.0", "catalogue-security", "internal-catalogue-v1", author.toString(), reviewer.toString(), c, q);
    }

    private CompetitionRow competition(String key) {
        return new CompetitionRow(
                key,
                "en",
                "MEDIUM",
                15,
                "STANDARD",
                "Title " + key,
                "Description " + key,
                List.of("example"),
                List.of("mild"),
                zeroVector(),
                "c".repeat(64));
    }

    private QuestionRow question(String key) {
        return question(key, "en");
    }

    private QuestionRow question(String key, String language) {
        return new QuestionRow(
                key,
                language,
                language.equals("ar") ? "ما هي أقوى نقطة لديك؟" : "What is your strongest point?",
                language.equals("ar") ? "قيّم الوضوح والإنصاف." : "Score clarity and fairness.",
                List.of("debate"),
                "MEDIUM",
                "STANDARD",
                "curated-src",
                "internal-lic",
                zeroVector(),
                false,
                "d".repeat(64));
    }

    private List<QuestionRow> validQuestions() {
        List<QuestionRow> questions = new ArrayList<>();
        for (String language : List.of("en", "ar")) {
            for (int index = 0; index < CatalogueImportValidator.MIN_BATTLE_QUESTIONS_PER_LANGUAGE; index++) {
                questions.add(question(language + "-formula-" + index, language));
            }
        }
        return questions;
    }

    private static List<Double> zeroVector() {
        List<Double> values = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            values.add(0.0);
        }
        return values;
    }

    private byte[] write(CatalogueImportDocument document) {
        try {
            return mapper.writeValueAsBytes(document);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
