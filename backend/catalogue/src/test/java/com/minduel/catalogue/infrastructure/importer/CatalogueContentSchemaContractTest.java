package com.minduel.catalogue.infrastructure.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Contract checks for competition/question import JSON Schemas (tickets 1162). */
final class CatalogueContentSchemaContractTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void competitionImportSchemaDefinesLanguageLifecycleVectorLicenceAndApproval() throws Exception {
        JsonNode schema = readSchema("competition-import.schema.json");
        assertEquals("object", schema.path("type").asText());
        List<String> required = textArray(schema.path("required"));
        assertTrue(required.contains("language"));
        assertTrue(required.contains("lifecycle"));
        assertTrue(required.contains("affinityVector"));
        assertTrue(required.contains("sourceRef"));
        assertTrue(required.contains("licenceRef"));
        assertTrue(required.contains("authorId"));
        assertTrue(required.contains("reviewerId"));
        assertTrue(required.contains("contentHash"));

        JsonNode language = schema.path("properties").path("language");
        assertTrue(language.path("enum").toString().contains("en"));
        assertTrue(language.path("enum").toString().contains("ar"));

        JsonNode lifecycle = schema.path("properties").path("lifecycle");
        String lifeEnum = lifecycle.path("enum").toString();
        assertTrue(lifeEnum.contains("DRAFT"));
        assertTrue(lifeEnum.contains("ACTIVE"));
        assertTrue(lifeEnum.contains("SUSPENDED"));

        JsonNode vector = schema.path("properties").path("affinityVector");
        assertEquals(32, vector.path("minItems").asInt());
        assertEquals(32, vector.path("maxItems").asInt());
        assertEquals(-1.0, vector.path("items").path("minimum").asDouble());
        assertEquals(1.0, vector.path("items").path("maximum").asDouble());

        assertEquals(
                200, schema.path("properties").path("title").path("maxLength").asInt());
        assertEquals(
                5000,
                schema.path("properties").path("description").path("maxLength").asInt());
        assertTrue(schema.path("properties").path("approval").has("$ref")
                || schema.path("$defs").path("approval").isObject());
        assertTrue(schema.path("properties")
                .path("contentHash")
                .path("pattern")
                .asText()
                .contains("64"));
    }

    @Test
    void questionImportSchemaDefinesLanguageLifecycleTextLimitsSourceLicenceAndApproval() throws Exception {
        JsonNode schema = readSchema("question-import.schema.json");
        List<String> required = textArray(schema.path("required"));
        assertTrue(required.contains("language"));
        assertTrue(required.contains("lifecycle"));
        assertTrue(required.contains("wording"));
        assertTrue(required.contains("scoringGuidance"));
        assertTrue(required.contains("sourceRef"));
        assertTrue(required.contains("licenceRef"));
        assertTrue(required.contains("authorId"));
        assertTrue(required.contains("reviewerId"));

        assertTrue(schema.path("properties")
                .path("language")
                .path("enum")
                .toString()
                .contains("en"));
        assertTrue(schema.path("properties")
                .path("language")
                .path("enum")
                .toString()
                .contains("ar"));
        assertEquals(
                2000,
                schema.path("properties").path("wording").path("maxLength").asInt());
        assertEquals(
                2000,
                schema.path("properties")
                        .path("scoringGuidance")
                        .path("maxLength")
                        .asInt());

        JsonNode target = schema.path("properties").path("affinityTarget");
        assertEquals(32, target.path("minItems").asInt());
        assertEquals(32, target.path("maxItems").asInt());
        assertTrue(schema.path("properties").has("neutralAffinityTarget"));
        assertTrue(schema.path("properties").path("approval").has("$ref")
                || schema.path("$defs").path("approval").isObject());
    }

    private static JsonNode readSchema(String fileName) throws Exception {
        Path cwd = Path.of("").toAbsolutePath();
        Path[] candidates = {
            cwd.resolve("contracts/content/" + fileName),
            cwd.resolve("../contracts/content/" + fileName),
            cwd.resolve("../../contracts/content/" + fileName),
            cwd.resolve("minduel/contracts/content/" + fileName)
        };
        for (Path p : candidates) {
            if (Files.isRegularFile(p.normalize())) {
                return MAPPER.readTree(p.normalize().toFile());
            }
        }
        throw new IllegalStateException(fileName + " not found near " + cwd);
    }

    private static List<String> textArray(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node != null && node.isArray()) {
            node.forEach(n -> values.add(n.asText()));
        }
        return values;
    }
}
