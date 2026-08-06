package com.minduel.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.assessment.application.AffinityConfidenceCalculator;
import com.minduel.assessment.application.AffinityVectorCalculator;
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
 * Cross-platform golden lock (KB §10.4): backend calculator output must equal {@code
 * contracts/golden/affinity-vector-golden.json} exactly (string-comparable six-decimal values).
 */
final class CrossPlatformGoldenVectorTest {
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();
    private static JsonNode ROOT;

    private final AffinityVectorCalculator vectorCalculator = new AffinityVectorCalculator();
    private final AffinityConfidenceCalculator confidenceCalculator = new AffinityConfidenceCalculator();

    @BeforeAll
    static void loadGolden() throws Exception {
        try (InputStream in =
                CrossPlatformGoldenVectorTest.class.getResourceAsStream("/golden/affinity-vector-golden.json")) {
            if (in != null) {
                ROOT = MAPPER.readTree(in);
                return;
            }
        }
        Path cwd = Path.of("").toAbsolutePath();
        Path[] candidates = {
            cwd.resolve("contracts/golden/affinity-vector-golden.json"),
            cwd.resolve("../contracts/golden/affinity-vector-golden.json"),
            cwd.resolve("../../contracts/golden/affinity-vector-golden.json"),
            cwd.resolve("minduel/contracts/golden/affinity-vector-golden.json")
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p.normalize())) {
                ROOT = MAPPER.readTree(p.normalize().toFile());
                return;
            }
        }
        throw new IllegalStateException("affinity-vector-golden.json not found near " + cwd);
    }

    @Test
    void goldenMetadataMatchesNormativePrecision() {
        assertEquals(
                "DECIMAL64",
                ROOT.path("precision").path("intermediateMathContext").asText());
        assertEquals(6, ROOT.path("precision").path("persistedScale").asInt());
        assertEquals(
                "HALF_EVEN", ROOT.path("precision").path("persistedRounding").asText());
        assertEquals(MathContext.DECIMAL64, VectorPrecision.INTERMEDIATE);
        assertEquals(RoundingMode.HALF_EVEN, VectorPrecision.PERSISTED_ROUNDING);
        assertEquals(32, ROOT.path("dimensionCount").asInt());
        assertTrue(ROOT.path("caseCount").asInt() >= 50);
    }

    @Test
    void backendVectorAndConfidenceExactlyEqualGoldenJsonForEveryCase() {
        int matched = 0;
        for (JsonNode c : ROOT.path("cases")) {
            String caseId = c.path("id").asText();
            ParsedCase parsed = parse(c);

            AffinityVector32 actualVector = vectorCalculator.calculate(parsed.vectorInput());
            AffinityConfidence32 actualConfidence = confidenceCalculator
                    .calculate(parsed.confidenceInput(), parsed.expectedItems())
                    .confidence();

            for (int d = 0; d < 32; d++) {
                int dimension = d + 1;
                String expectedV = c.path("expectedVector").get(d).asText();
                String expectedC = c.path("expectedConfidence").get(d).asText();
                String actualV = actualVector.valueAt(dimension).toPlainString();
                String actualC = actualConfidence.valueAt(dimension).toPlainString();
                assertEquals(expectedV, actualV, () -> caseId + " vector[" + dimension + "]");
                assertEquals(expectedC, actualC, () -> caseId + " confidence[" + dimension + "]");
                // Also numeric equality after parse
                assertEquals(
                        0,
                        new BigDecimal(expectedV).compareTo(actualVector.valueAt(dimension)),
                        () -> caseId + " vector numeric dim " + dimension);
                assertEquals(
                        0,
                        new BigDecimal(expectedC).compareTo(actualConfidence.valueAt(dimension)),
                        () -> caseId + " confidence numeric dim " + dimension);
            }
            matched++;
        }
        assertEquals(ROOT.path("caseCount").asInt(), matched);
        assertTrue(matched >= 50);
    }

    @Test
    void goldenCasesIncludeRequiredScenarioFamilies() {
        List<String> categories = new ArrayList<>();
        for (JsonNode c : ROOT.path("cases")) {
            categories.add(c.path("category").asText());
        }
        for (String required : List.of(
                "all-A",
                "all-B",
                "alternating",
                "reverse-keys",
                "contradictions",
                "missing-denominator",
                "random-seeded")) {
            assertTrue(categories.contains(required), "missing category " + required);
        }
    }

    private static ParsedCase parse(JsonNode c) {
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
            qualities.put(itemId, new BigDecimal(item.path("quality").asText("1.0")));

            List<ItemWeight> rows = new ArrayList<>();
            JsonNode w = item.path("weights");
            for (int d = 0; d < 32; d++) {
                BigDecimal weight = new BigDecimal(w.get(d).asText());
                if (weight.signum() != 0) {
                    rows.add(new ItemWeight(itemId, (short) (d + 1), weight));
                }
            }
            if (rows.isEmpty()) {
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

        return new ParsedCase(
                VectorCalculationInput.of(versionId, vectorResponses, weights, qualities, pairs),
                VectorCalculationInput.of(versionId, confidenceResponses, weights, qualities, pairs),
                c.path("expectedItems").asInt(confidenceResponses.size()));
    }

    private record ParsedCase(
            VectorCalculationInput vectorInput, VectorCalculationInput confidenceInput, int expectedItems) {}
}
