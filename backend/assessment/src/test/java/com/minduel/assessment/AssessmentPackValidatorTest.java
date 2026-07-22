package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Item;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Localisation;
import com.minduel.assessment.infrastructure.importer.AssessmentPackImporter;
import com.minduel.assessment.infrastructure.importer.AssessmentPackValidator;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pack validator coverage (ticket 1124): item count 99/101, missing Arabic, duplicate IDs, wrong
 * weight count, invalid range, self-approval and hash mismatch.
 */
final class AssessmentPackValidatorTest {
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    @Test
    void acceptsValidSyntheticPack() {
        AssessmentPackValidator.validate(validPack());
    }

    @Test
    void rejectsNinetyNineAndOneHundredOneItems() {
        AssessmentPackDocument ninetyNine = packWithItemCount(99);
        List<String> e99 = AssessmentPackValidator.collectErrors(ninetyNine);
        assertTrue(e99.stream().anyMatch(e -> e.contains("exactly 100 items") && e.contains("99")));

        AssessmentPackDocument oneOhOne = packWithItemCount(101);
        List<String> e101 = AssessmentPackValidator.collectErrors(oneOhOne);
        assertTrue(e101.stream().anyMatch(e -> e.contains("exactly 100 items") && e.contains("101")));
    }

    @Test
    void rejectsMissingArabicLocalisation() {
        AssessmentPackDocument base = validPack();
        List<Item> items = new ArrayList<>(base.items());
        Item first = items.getFirst();
        Map<String, Localisation> onlyEn = new HashMap<>();
        onlyEn.put("en", first.localisations().get("en"));
        items.set(
                0,
                new Item(
                        first.stableKey(),
                        first.ordinal(),
                        first.reverseKey(),
                        first.itemQuality(),
                        first.weights(),
                        onlyEn));
        List<String> errors = AssessmentPackValidator.collectErrors(rehash(base, items, base.consistencyPairs()));
        assertTrue(errors.stream().anyMatch(e -> e.contains("en and ar")));
    }

    @Test
    void rejectsDuplicateStableKeys() {
        AssessmentPackDocument base = validPack();
        List<Item> items = new ArrayList<>(base.items());
        Item second = items.get(1);
        items.set(
                1,
                new Item(
                        items.get(0).stableKey(),
                        second.ordinal(),
                        second.reverseKey(),
                        second.itemQuality(),
                        second.weights(),
                        second.localisations()));
        List<String> errors = AssessmentPackValidator.collectErrors(rehash(base, items, base.consistencyPairs()));
        assertTrue(errors.stream().anyMatch(e -> e.contains("duplicate stableKey")));
    }

    @Test
    void rejectsWrongWeightCount() {
        AssessmentPackDocument base = validPack();
        List<Item> items = new ArrayList<>(base.items());
        Item first = items.getFirst();
        items.set(
                0,
                new Item(
                        first.stableKey(),
                        first.ordinal(),
                        first.reverseKey(),
                        first.itemQuality(),
                        List.of(0.1, 0.2, 0.3),
                        first.localisations()));
        List<String> errors = AssessmentPackValidator.collectErrors(rehash(base, items, base.consistencyPairs()));
        assertTrue(errors.stream().anyMatch(e -> e.contains("exactly 32")));
    }

    @Test
    void rejectsInvalidWeightRange() {
        AssessmentPackDocument base = validPack();
        List<Item> items = new ArrayList<>(base.items());
        List<Double> bad = new ArrayList<>(zeroWeights());
        bad.set(5, -1.25);
        Item first = items.getFirst();
        items.set(
                0,
                new Item(
                        first.stableKey(),
                        first.ordinal(),
                        first.reverseKey(),
                        first.itemQuality(),
                        bad,
                        first.localisations()));
        List<String> errors = AssessmentPackValidator.collectErrors(rehash(base, items, base.consistencyPairs()));
        assertTrue(errors.stream().anyMatch(e -> e.contains("[-1, 1]")));
    }

    @Test
    void rejectsSelfApproval() {
        AssessmentPackDocument base = validPack();
        UUID same = UUID.randomUUID();
        AssessmentPackDocument self = new AssessmentPackDocument(
                base.schemaVersion(),
                base.assessmentId(),
                base.semanticVersion(),
                base.algorithmVersion(),
                base.lifecycle(),
                false,
                base.contentHash(),
                same.toString(),
                same.toString(),
                null,
                base.items(),
                base.consistencyPairs());
        // Recompute hash with identical author/reviewer so only self-approval fails if hash depends on them
        self = rehash(self, self.items(), self.consistencyPairs());
        List<String> errors = AssessmentPackValidator.collectErrors(self);
        assertTrue(errors.stream().anyMatch(e -> e.contains("self-approval")));
    }

    @Test
    void rejectsContentHashMismatch() {
        AssessmentPackDocument base = validPack();
        AssessmentPackDocument tampered = new AssessmentPackDocument(
                base.schemaVersion(),
                base.assessmentId(),
                base.semanticVersion(),
                base.algorithmVersion(),
                base.lifecycle(),
                false,
                "d".repeat(64),
                base.authorId(),
                base.reviewerId(),
                null,
                base.items(),
                base.consistencyPairs());
        List<String> errors = AssessmentPackValidator.collectErrors(tampered);
        assertTrue(errors.stream().anyMatch(e -> e.contains("contentHash mismatch")));
    }

    @Test
    void rejectsWordingHashMismatch() {
        AssessmentPackDocument base = validPack();
        List<Item> items = new ArrayList<>(base.items());
        Item first = items.getFirst();
        Map<String, Localisation> locs = new HashMap<>(first.localisations());
        locs.put("en", new Localisation("Safe wording 1", "Option A", "Option B", "e".repeat(64)));
        items.set(
                0,
                new Item(
                        first.stableKey(),
                        first.ordinal(),
                        first.reverseKey(),
                        first.itemQuality(),
                        first.weights(),
                        locs));
        // Keep a correct pack contentHash for a different payload so wording hash is the signal
        AssessmentPackDocument draft = new AssessmentPackDocument(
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
                base.consistencyPairs());
        String hash = AssessmentPackValidator.computeCanonicalContentHash(draft);
        AssessmentPackDocument withHash = new AssessmentPackDocument(
                draft.schemaVersion(),
                draft.assessmentId(),
                draft.semanticVersion(),
                draft.algorithmVersion(),
                draft.lifecycle(),
                false,
                hash,
                draft.authorId(),
                draft.reviewerId(),
                null,
                items,
                draft.consistencyPairs());
        List<String> errors = AssessmentPackValidator.collectErrors(withHash);
        assertTrue(errors.stream().anyMatch(e -> e.contains("wordingHash mismatch")));
    }

    @Test
    void rejectsProductionLifecycleAndApproval() {
        AssessmentPackDocument base = validPack();
        AssessmentPackDocument active = new AssessmentPackDocument(
                base.schemaVersion(),
                base.assessmentId(),
                base.semanticVersion(),
                base.algorithmVersion(),
                "ACTIVE",
                true,
                base.contentHash(),
                base.authorId(),
                base.reviewerId(),
                new AssessmentPackDocument.Approval("APPROVED", base.reviewerId(), null, "no"),
                base.items(),
                base.consistencyPairs());
        List<String> errors = AssessmentPackValidator.collectErrors(active);
        assertTrue(errors.stream().anyMatch(e -> e.contains("DRAFT or PILOT")));
        assertTrue(errors.stream().anyMatch(e -> e.contains("productionApproved")));
    }

    @Test
    void candidateResourceIsPilotOnlyAndValidates() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/content/acp-1-candidate.json")) {
            assertTrue(in != null, "classpath content/acp-1-candidate.json must exist");
            AssessmentPackDocument pack = MAPPER.readValue(in, AssessmentPackDocument.class);
            assertEquals("PILOT", pack.lifecycle());
            assertFalse(Boolean.TRUE.equals(pack.productionApproved()));
            assertEquals(100, pack.items().size());
            assertEquals(32, pack.items().getFirst().weights().size());
            assertTrue(pack.items().getFirst().localisations().containsKey("en"));
            assertTrue(pack.items().getFirst().localisations().containsKey("ar"));
            AssessmentPackValidator.validate(pack);
            var imported = new AssessmentPackImporter().importDocument(pack);
            assertEquals("DRAFT", imported.version().lifecycle());
            assertEquals(100, imported.itemCount());
        }
    }

    @Test
    void assessmentPackSchemaDefinesRequiredContractFields() throws Exception {
        // Schema lives under monorepo contracts/; also assert structural contract via resource path marker.
        JsonNode schema;
        try (InputStream fromModule = getClass().getResourceAsStream("/content/assessment-pack.schema.json")) {
            if (fromModule != null) {
                schema = MAPPER.readTree(fromModule);
            } else {
                // Fall back to relative monorepo path from CWD when not on classpath
                java.nio.file.Path p = java.nio.file.Path.of(
                                "..", "..", "contracts", "content", "assessment-pack.schema.json")
                        .normalize();
                if (!java.nio.file.Files.isRegularFile(p)) {
                    p = java.nio.file.Path.of("contracts", "content", "assessment-pack.schema.json");
                }
                if (!java.nio.file.Files.isRegularFile(p)) {
                    p = java.nio.file.Path.of("..", "contracts", "content", "assessment-pack.schema.json")
                            .normalize();
                }
                // Resolve from assessment module or repo roots used in IDE/Maven
                java.nio.file.Path cwd = java.nio.file.Path.of("").toAbsolutePath();
                java.nio.file.Path[] candidates = {
                    cwd.resolve("../../contracts/content/assessment-pack.schema.json")
                            .normalize(),
                    cwd.resolve("../contracts/content/assessment-pack.schema.json")
                            .normalize(),
                    cwd.resolve("contracts/content/assessment-pack.schema.json").normalize(),
                    cwd.resolve("minduel/contracts/content/assessment-pack.schema.json")
                            .normalize(),
                    cwd.getParent() != null
                            ? cwd.getParent().resolve("contracts/content/assessment-pack.schema.json")
                            : null
                };
                java.nio.file.Path found = null;
                for (java.nio.file.Path c : candidates) {
                    if (c != null && java.nio.file.Files.isRegularFile(c)) {
                        found = c;
                        break;
                    }
                }
                assertTrue(found != null, "assessment-pack.schema.json not found near " + cwd);
                schema = MAPPER.readTree(found.toFile());
            }
        }
        assertEquals("object", schema.path("type").asText());
        assertTrue(schema.path("required").isArray());
        List<String> required = new ArrayList<>();
        schema.path("required").forEach(n -> required.add(n.asText()));
        assertTrue(required.contains("items"));
        assertTrue(required.contains("contentHash"));
        assertTrue(required.contains("authorId"));
        assertTrue(required.contains("reviewerId"));
        assertTrue(required.contains("lifecycle"));
        assertTrue(schema.path("properties").path("items").path("minItems").asInt() == 100);
        assertTrue(schema.path("$defs")
                        .path("item")
                        .path("properties")
                        .path("weights")
                        .path("minItems")
                        .asInt()
                == 32);
        assertTrue(schema.path("$defs")
                .path("item")
                .path("properties")
                .path("localisations")
                .path("required")
                .toString()
                .contains("en"));
        assertTrue(schema.path("$defs")
                .path("item")
                .path("properties")
                .path("localisations")
                .path("required")
                .toString()
                .contains("ar"));
        assertTrue(schema.path("properties")
                .path("lifecycle")
                .path("enum")
                .toString()
                .contains("DRAFT"));
        assertTrue(schema.path("properties")
                .path("lifecycle")
                .path("enum")
                .toString()
                .contains("PILOT"));
    }

    private static AssessmentPackDocument packWithItemCount(int count) {
        List<Item> items = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            Map<String, Localisation> locs = Map.of(
                    "en", loc("Safe wording " + i, "Option A", "Option B"),
                    "ar", loc("نص " + i, "خيار أ", "خيار ب"));
            items.add(new Item("item." + i, Math.min(i, 100), false, 0.5, zeroWeights(), locs));
        }
        AssessmentPackDocument draft = AssessmentPackDocument.of(
                "1.0",
                "1.0.0",
                "affinity-v1",
                "c".repeat(64),
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                items,
                List.of());
        return rehash(draft, items, List.of());
    }

    private static AssessmentPackDocument validPack() {
        List<Item> items = new ArrayList<>(100);
        for (int i = 1; i <= 100; i++) {
            Map<String, Localisation> locs = Map.of(
                    "en", loc("Safe wording " + i, "Option A", "Option B"),
                    "ar", loc("نص " + i, "خيار أ", "خيار ب"));
            items.add(new Item("item." + i, i, false, 0.85, zeroWeights(), locs));
        }
        AssessmentPackDocument draft = AssessmentPackDocument.of(
                "1.0",
                "1.0.0",
                "affinity-v1",
                "c".repeat(64),
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                items,
                List.of());
        return rehash(draft, items, List.of());
    }

    private static AssessmentPackDocument rehash(
            AssessmentPackDocument base, List<Item> items, List<AssessmentPackDocument.ConsistencyPair> pairs) {
        AssessmentPackDocument draft = new AssessmentPackDocument(
                base.schemaVersion(),
                base.assessmentId() == null ? "ACP-1" : base.assessmentId(),
                base.semanticVersion(),
                base.algorithmVersion(),
                base.lifecycle() == null ? "DRAFT" : base.lifecycle(),
                false,
                "c".repeat(64),
                base.authorId(),
                base.reviewerId(),
                null,
                items,
                pairs == null ? List.of() : pairs);
        String hash = AssessmentPackValidator.computeCanonicalContentHash(draft);
        return new AssessmentPackDocument(
                draft.schemaVersion(),
                draft.assessmentId(),
                draft.semanticVersion(),
                draft.algorithmVersion(),
                draft.lifecycle(),
                false,
                hash,
                draft.authorId(),
                draft.reviewerId(),
                null,
                items,
                draft.consistencyPairs());
    }

    private static Localisation loc(String wording, String a, String b) {
        return new Localisation(wording, a, b, AssessmentPackImporter.sha256Hex(wording));
    }

    private static List<Double> zeroWeights() {
        List<Double> w = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            w.add(0.0);
        }
        return w;
    }
}
