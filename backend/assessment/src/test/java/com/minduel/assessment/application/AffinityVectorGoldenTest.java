package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.assessment.domain.AffinityConfidence32;
import com.minduel.assessment.domain.AffinityVector32;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.domain.VectorCalculationInput;
import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import com.minduel.assessment.domain.VectorPrecision;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Golden fixture regression for KB §10.4 / §10.5 under DECIMAL64 + HALF_EVEN scale-6 persistence.
 */
final class AffinityVectorGoldenTest {
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();
    private static JsonNode ROOT;

    private final AffinityVectorCalculator vectorCalculator = new AffinityVectorCalculator();
    private final AffinityConfidenceCalculator confidenceCalculator = new AffinityConfidenceCalculator();

    @BeforeAll
    static void loadFixture() throws Exception {
        try (InputStream in =
                AffinityVectorGoldenTest.class.getResourceAsStream("/golden/affinity-vector-golden.json")) {
            if (in != null) {
                ROOT = MAPPER.readTree(in);
                return;
            }
        }
        Path[] candidates = {
            Path.of("contracts/golden/affinity-vector-golden.json"),
            Path.of("../contracts/golden/affinity-vector-golden.json"),
            Path.of("../../contracts/golden/affinity-vector-golden.json"),
            Path.of("minduel/contracts/golden/affinity-vector-golden.json")
        };
        Path cwd = Path.of("").toAbsolutePath();
        for (Path rel : candidates) {
            Path p = cwd.resolve(rel).normalize();
            if (Files.isRegularFile(p)) {
                ROOT = MAPPER.readTree(p.toFile());
                return;
            }
        }
        throw new IllegalStateException("affinity-vector-golden.json not found near " + cwd);
    }

    @Test
    void goldenPackDocumentsPrecisionRulesAndHasAtLeastFiftyCases() {
        assertEquals(
                "DECIMAL64",
                ROOT.path("precision").path("intermediateMathContext").asText());
        assertEquals(6, ROOT.path("precision").path("persistedScale").asInt());
        assertEquals(
                "HALF_EVEN", ROOT.path("precision").path("persistedRounding").asText());
        assertTrue(ROOT.path("caseCount").asInt() >= 50);
        assertTrue(ROOT.path("cases").size() >= 50);
        assertEquals(MathContext.DECIMAL64, VectorPrecision.INTERMEDIATE);
        assertEquals(RoundingMode.HALF_EVEN, VectorPrecision.PERSISTED_ROUNDING);
    }

    @Test
    void goldenPackCoversRequiredCategories() {
        List<String> categories = new ArrayList<>();
        for (JsonNode c : ROOT.path("cases")) {
            categories.add(c.path("category").asText());
        }
        assertTrue(categories.contains("all-A"));
        assertTrue(categories.contains("all-B"));
        assertTrue(categories.contains("alternating"));
        assertTrue(categories.contains("reverse-keys"));
        assertTrue(categories.contains("contradictions"));
        assertTrue(categories.contains("missing-denominator"));
        assertTrue(categories.contains("random-seeded"));
    }

    @Test
    void allGoldenCasesMatchVectorAndConfidenceCalculators() {
        int checked = 0;
        for (JsonNode c : ROOT.path("cases")) {
            String id = c.path("id").asText();
            GoldenCase golden = parseCase(c);
            AffinityVector32 actualVector = vectorCalculator.calculate(golden.vectorInput());
            AffinityConfidence32 actualConfidence = confidenceCalculator
                    .calculate(golden.confidenceInput(), golden.expectedItems())
                    .confidence();

            for (int d = 1; d <= 32; d++) {
                assertEquals(
                        0,
                        golden.expectedVector().valueAt(d).compareTo(actualVector.valueAt(d)),
                        () -> id + " vector dim mismatch");
                assertEquals(
                        0,
                        golden.expectedConfidence().valueAt(d).compareTo(actualConfidence.valueAt(d)),
                        () -> id + " confidence dim mismatch");
            }
            checked++;
        }
        assertTrue(checked >= 50);
    }

    private static GoldenCase parseCase(JsonNode c) {
        UUID versionId = UUID.nameUUIDFromBytes(c.path("id").asText().getBytes());
        Map<String, UUID> itemIds = new LinkedHashMap<>();
        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        Map<UUID, BigDecimal> qualities = new LinkedHashMap<>();
        List<OrderedResponse> vectorResponses = new ArrayList<>();
        List<OrderedResponse> confidenceResponses = new ArrayList<>();

        JsonNode items = c.path("items");
        JsonNode answers = c.path("answers");
        for (int i = 0; i < items.size(); i++) {
            JsonNode item = items.get(i);
            String stable = item.path("id").asText();
            UUID itemId = UUID.nameUUIDFromBytes((c.path("id").asText() + ":" + stable).getBytes());
            itemIds.put(stable, itemId);
            int ordinal = item.path("ordinal").asInt(i + 1);
            boolean reverse = item.path("reverseKey").asBoolean(false);
            BigDecimal quality = new BigDecimal(item.path("quality").asText("1.0"));
            qualities.put(itemId, quality);

            List<ItemWeight> rows = new ArrayList<>(32);
            JsonNode w = item.path("weights");
            for (int d = 0; d < 32; d++) {
                BigDecimal weight = new BigDecimal(w.get(d).asText());
                if (weight.signum() != 0) {
                    rows.add(new ItemWeight(itemId, (short) (d + 1), weight));
                }
            }
            if (rows.isEmpty()) {
                // Explicit zero-weight catalogue rows still need a weight entry for input validation.
                rows.add(new ItemWeight(itemId, (short) 1, BigDecimal.ZERO));
            }
            weights.put(itemId, rows);

            short rawAnswer = (short) answers.get(i).asInt();
            confidenceResponses.add(OrderedResponse.of(itemId, ordinal, rawAnswer));
            short answer = rawAnswer;
            if (reverse) {
                answer = (short) -answer;
            }
            vectorResponses.add(OrderedResponse.of(itemId, ordinal, answer));
        }

        List<ConsistencyPair> pairs = new ArrayList<>();
        for (JsonNode p : c.path("consistencyPairs")) {
            pairs.add(new ConsistencyPair(
                    UUID.randomUUID(),
                    versionId,
                    itemIds.get(p.path("firstItemId").asText()),
                    itemIds.get(p.path("secondItemId").asText()),
                    p.path("relation").asText(),
                    new BigDecimal(p.path("weight").asText())));
        }

        VectorCalculationInput vectorInput =
                VectorCalculationInput.of(versionId, vectorResponses, weights, qualities, pairs);
        VectorCalculationInput confidenceInput =
                VectorCalculationInput.of(versionId, confidenceResponses, weights, qualities, pairs);

        List<BigDecimal> expV = new ArrayList<>(32);
        List<BigDecimal> expC = new ArrayList<>(32);
        for (JsonNode v : c.path("expectedVector")) {
            expV.add(new BigDecimal(v.asText()));
        }
        for (JsonNode v : c.path("expectedConfidence")) {
            expC.add(new BigDecimal(v.asText()));
        }
        return new GoldenCase(
                vectorInput,
                confidenceInput,
                c.path("expectedItems").asInt(confidenceResponses.size()),
                AffinityVector32.of(expV),
                AffinityConfidence32.of(expC));
    }

    private record GoldenCase(
            VectorCalculationInput vectorInput,
            VectorCalculationInput confidenceInput,
            int expectedItems,
            AffinityVector32 expectedVector,
            AffinityConfidence32 expectedConfidence) {}
}
