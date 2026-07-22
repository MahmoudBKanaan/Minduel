package com.minduel.assessment.infrastructure.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Item;
import com.minduel.assessment.infrastructure.importer.AssessmentPackImporter.ImportedAssessmentPack;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class AssessmentPackImporterTest {
    private static final Instant NOW = Instant.parse("2026-07-26T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final AssessmentPackImporter importer =
            new AssessmentPackImporter(new ObjectMapper().findAndRegisterModules(), CLOCK);

    @Test
    void importsValidatedPackWithHundredItemsLanguagesWeightsAndReviewMetadata() throws Exception {
        AssessmentPackDocument document = AssessmentPackValidatorTest.validPack();
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(document);

        ImportedAssessmentPack imported = importer.importJson(json);
        assertEquals(100, imported.itemCount());
        assertEquals(document.semanticVersion(), imported.version().semanticVersion());
        assertEquals("DRAFT", imported.version().lifecycle());
        assertEquals(document.contentHash(), imported.contentHash());
        assertEquals(UUID.fromString(document.authorId()), imported.authorId());
        assertEquals(UUID.fromString(document.reviewerId()), imported.reviewerId());

        var first = imported.items().getFirst();
        assertEquals(32, first.weights().size());
        assertEquals(2, first.localisations().size());
        assertTrue(first.localisations().stream().anyMatch(l -> "en".equals(l.language())));
        assertTrue(first.localisations().stream().anyMatch(l -> "ar".equals(l.language())));
        assertEquals(1, first.item().ordinal());
        assertTrue(first.item().hasFullWeightVector());
    }

    @Test
    void rejectsInvalidJsonAndInvalidPackContent() {
        assertThrows(IllegalArgumentException.class, () -> importer.importJson("{not-json"));
        AssessmentPackDocument incomplete = AssessmentPackDocument.of(
                "1.0",
                "1.0.0",
                "affinity-v1",
                "a".repeat(64),
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                List.of(),
                List.of());
        assertThrows(IllegalArgumentException.class, () -> importer.importDocument(incomplete));
    }

    @Test
    void importsConsistencyPairsWhenPresent() {
        AssessmentPackDocument base = AssessmentPackValidatorTest.validPack();
        List<Item> items = base.items();
        AssessmentPackDocument withPairs = new AssessmentPackDocument(
                base.schemaVersion(),
                base.assessmentId(),
                base.semanticVersion(),
                base.algorithmVersion(),
                base.lifecycle(),
                false,
                "c".repeat(64),
                base.authorId(),
                base.reviewerId(),
                null,
                items,
                List.of(new AssessmentPackDocument.ConsistencyPair("item.1", "item.2", "SAME", 0.75)));
        String hash = AssessmentPackValidator.computeCanonicalContentHash(withPairs);
        withPairs = new AssessmentPackDocument(
                withPairs.schemaVersion(),
                withPairs.assessmentId(),
                withPairs.semanticVersion(),
                withPairs.algorithmVersion(),
                withPairs.lifecycle(),
                false,
                hash,
                withPairs.authorId(),
                withPairs.reviewerId(),
                null,
                items,
                withPairs.consistencyPairs());
        ImportedAssessmentPack imported = importer.importDocument(withPairs);
        assertEquals(1, imported.consistencyPairs().size());
        assertEquals("SAME", imported.consistencyPairs().getFirst().relation());
    }

    @Test
    void sha256HelperProduces64HexChars() {
        String hash = AssessmentPackImporter.sha256Hex("minduel-assessment-pack");
        assertEquals(64, hash.length());
        assertTrue(hash.matches("[0-9a-f]{64}"));
    }

    @Test
    void importsClasspathAcp1CandidateAsDraftOnly() throws Exception {
        try (var in = getClass().getResourceAsStream("/content/acp-1-candidate.json")) {
            assertTrue(in != null);
            ImportedAssessmentPack imported = importer.importJson(in);
            assertEquals(100, imported.itemCount());
            assertEquals("DRAFT", imported.version().lifecycle());
            assertEquals("0.1.0-candidate", imported.version().semanticVersion());
            assertEquals(4, imported.consistencyPairs().size());
        }
    }
}
