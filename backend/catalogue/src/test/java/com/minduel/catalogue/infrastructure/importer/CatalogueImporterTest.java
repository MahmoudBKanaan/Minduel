package com.minduel.catalogue.infrastructure.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.CompetitionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.QuestionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportValidator.CatalogueImportException;
import com.minduel.catalogue.infrastructure.importer.CatalogueImporter.ImportRequest;
import com.minduel.catalogue.infrastructure.importer.CatalogueImporter.ImportedCatalogue;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class CatalogueImporterTest {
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
    void importsValidJsonAtomicallyAsDraftOnly() throws Exception {
        CatalogueImportDocument document = validDocument();
        byte[] payload = mapper.writeValueAsBytes(document);
        ImportedCatalogue imported = importer.importAtomic(new ImportRequest(
                "application/json", payload, "CLEAN", "ACCEPTED:" + document.licenceRef()));

        assertEquals("catalogue-import-1", imported.catalogueVersionLabel());
        assertEquals(1, imported.competitionCount());
        assertEquals(1, imported.questionCount());
        assertEquals(ContentLifecycle.DRAFT, imported.competitions().getFirst().version().stage());
        assertEquals(ContentLifecycle.DRAFT, imported.questions().getFirst().version().stage());
        assertEquals(32, imported.competitions().getFirst().vector().values().length);
        assertEquals(64, imported.contentFingerprint().length());
    }

    @Test
    void rejectsDisallowedMimeAndBadMagicBytes() {
        byte[] json = "{\"schemaVersion\":\"1.0\"}".getBytes(StandardCharsets.UTF_8);
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest(
                        "application/x-msdownload", json, "CLEAN", "ACCEPTED:lic")));
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest(
                        "application/json",
                        new byte[] {0x00, 0x01, 0x02, 0x03},
                        "CLEAN",
                        "ACCEPTED:lic")));
    }

    @Test
    void rejectsMalwareHitAndMissingLicenceAcceptance() throws Exception {
        byte[] payload = mapper.writeValueAsBytes(validDocument());
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest(
                        "application/json", payload, "INFECTED", "ACCEPTED:internal-catalogue-v1")));
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest("application/json", payload, "CLEAN", "")));
    }

    @Test
    void rejectsSchemaAndRowLimitViolations() {
        List<String> errors = CatalogueImportValidator.collectErrors(new CatalogueImportDocument(
                "9.9",
                "x",
                "lic",
                author.toString(),
                author.toString(),
                List.of(),
                List.of()));
        assertTrue(errors.stream().anyMatch(e -> e.contains("schemaVersion") || e.contains("self-approval")));

        List<CompetitionRow> tooMany = new ArrayList<>();
        for (int i = 0; i < CatalogueImportValidator.MAX_COMPETITIONS + 1; i++) {
            tooMany.add(competitionRow("c-" + i));
        }
        List<String> rowErrors = CatalogueImportValidator.collectErrors(new CatalogueImportDocument(
                "1.0",
                "label",
                "lic",
                author.toString(),
                reviewer.toString(),
                tooMany,
                List.of()));
        assertTrue(rowErrors.stream().anyMatch(e -> e.contains("row limit")));
    }

    @Test
    void rejectsCsvWithoutJsonPack() {
        byte[] csv = "type,stableKey\ncompetition,key-1\n".getBytes(StandardCharsets.UTF_8);
        assertThrows(
                CatalogueImportException.class,
                () -> importer.importAtomic(new ImportRequest("text/csv", csv, "CLEAN", "ACCEPTED:lic")));
    }

    @Test
    void detectFormatRecognisesJsonMagic() {
        assertEquals(
                CatalogueImporter.DetectedFormat.JSON,
                CatalogueImporter.detectFormatAndMagic(
                        "application/json; charset=utf-8",
                        "  \n{ \"a\": 1 }".getBytes(StandardCharsets.UTF_8)));
    }

    private CatalogueImportDocument validDocument() {
        return new CatalogueImportDocument(
                "1.0",
                "catalogue-import-1",
                "internal-catalogue-v1",
                author.toString(),
                reviewer.toString(),
                List.of(competitionRow("comp-1")),
                List.of(questionRow("q-1")));
    }

    private CompetitionRow competitionRow(String key) {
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

    private QuestionRow questionRow(String key) {
        return new QuestionRow(
                key,
                "en",
                "What is your strongest point?",
                "Score clarity and fairness.",
                List.of("debate"),
                "MEDIUM",
                "STANDARD",
                "curated-src",
                "internal-lic",
                zeroVector(),
                false,
                "d".repeat(64));
    }

    private static List<Double> zeroVector() {
        List<Double> values = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            values.add(0.0);
        }
        return values;
    }
}
