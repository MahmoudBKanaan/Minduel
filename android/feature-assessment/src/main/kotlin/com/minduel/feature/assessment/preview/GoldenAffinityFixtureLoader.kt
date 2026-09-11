package com.minduel.feature.assessment.preview

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * Loads shared `affinity-vector-golden.json` for non-authoritative Android preview checks.
 * Production matching never uses these client-side results.
 */
object GoldenAffinityFixtureLoader {
    data class GoldenCase(
        val id: String,
        val category: String,
        val expectedItems: Int,
        val vectorInput: PreviewAffinityVectorCalculator.Input,
        val confidenceInput: PreviewAffinityConfidenceCalculator.Input,
        val expectedVector: List<BigDecimal>,
        val expectedConfidence: List<BigDecimal>,
    )

    data class GoldenPack(
        val caseCount: Int,
        val intermediateMathContext: String,
        val persistedScale: Int,
        val persistedRounding: String,
        val cases: List<GoldenCase>,
        val nonAuthoritativeLabel: String = PreviewVectorPrecision.NON_AUTHORITATIVE_LABEL,
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun loadFromClasspath(
        classLoader: ClassLoader =
            GoldenAffinityFixtureLoader::class.java.classLoader ?: ClassLoader.getSystemClassLoader(),
    ): GoldenPack {
        val stream =
            classLoader.getResourceAsStream("golden/affinity-vector-golden.json")
                ?: Files.newInputStream(findOnDisk())
        return stream.use { parse(it) }
    }

    fun loadFromPath(path: Path): GoldenPack = Files.newInputStream(path).use { parse(it) }

    private fun parse(stream: InputStream): GoldenPack {
        val root = json.parseToJsonElement(stream.bufferedReader().readText()).jsonObject
        val precision = root.getValue("precision").jsonObject
        val casesJson = root.getValue("cases").jsonArray
        val cases = casesJson.map { parseCase(it.jsonObject) }
        return GoldenPack(
            caseCount = root.getValue("caseCount").jsonPrimitive.int,
            intermediateMathContext = precision.getValue("intermediateMathContext").jsonPrimitive.content,
            persistedScale = precision.getValue("persistedScale").jsonPrimitive.int,
            persistedRounding = precision.getValue("persistedRounding").jsonPrimitive.content,
            cases = cases,
        )
    }

    @Suppress("LongMethod")
    private fun parseCase(c: JsonObject): GoldenCase {
        val caseId = c.getValue("id").jsonPrimitive.content
        val items = c.getValue("items").jsonArray
        val answers = c.getValue("answers").jsonArray
        val weightsByItem = LinkedHashMap<String, List<PreviewAffinityVectorCalculator.ItemWeight>>()
        val qualityByItem = LinkedHashMap<String, BigDecimal>()
        val responses = ArrayList<PreviewAffinityVectorCalculator.OrderedResponse>()
        val rawResponses = ArrayList<PreviewAffinityVectorCalculator.OrderedResponse>()

        for (i in items.indices) {
            val item = items[i].jsonObject
            val itemId = item.getValue("id").jsonPrimitive.content
            val ordinal = item["ordinal"]?.jsonPrimitive?.intOrNull ?: (i + 1)
            val reverse = item["reverseKey"]?.jsonPrimitive?.booleanOrNull ?: false
            qualityByItem[itemId] = BigDecimal(item["quality"]?.jsonPrimitive?.contentOrNull ?: "1.0")
            val wArr = item.getValue("weights").jsonArray
            val rows = ArrayList<PreviewAffinityVectorCalculator.ItemWeight>()
            for (d in 0 until 32) {
                val w = BigDecimal(wArr[d].jsonPrimitive.content)
                if (w.signum() != 0) {
                    rows.add(
                        PreviewAffinityVectorCalculator.ItemWeight(
                            itemId = itemId,
                            dimensionId = d + 1,
                            weight = w,
                        ),
                    )
                }
            }
            if (rows.isEmpty()) {
                rows.add(
                    PreviewAffinityVectorCalculator.ItemWeight(
                        itemId = itemId,
                        dimensionId = 1,
                        weight = BigDecimal.ZERO,
                    ),
                )
            }
            weightsByItem[itemId] = rows
            val rawAnswer = answers[i].jsonPrimitive.int.toShort()
            var answer = rawAnswer
            if (reverse) answer = (-answer).toShort()
            rawResponses.add(
                PreviewAffinityVectorCalculator.OrderedResponse(
                    itemId = itemId,
                    ordinal = ordinal,
                    answer = rawAnswer,
                ),
            )
            responses.add(
                PreviewAffinityVectorCalculator.OrderedResponse(
                    itemId = itemId,
                    ordinal = ordinal,
                    answer = answer,
                ),
            )
        }

        val pairs = ArrayList<PreviewAffinityConfidenceCalculator.ConsistencyPair>()
        val pairsJson = c["consistencyPairs"]?.jsonArray ?: JsonArray(emptyList())
        for (element in pairsJson) {
            val p = element.jsonObject
            pairs.add(
                PreviewAffinityConfidenceCalculator.ConsistencyPair(
                    firstItemId = p.getValue("firstItemId").jsonPrimitive.content,
                    secondItemId = p.getValue("secondItemId").jsonPrimitive.content,
                    relation = p.getValue("relation").jsonPrimitive.content,
                    weight = BigDecimal(p.getValue("weight").jsonPrimitive.content),
                ),
            )
        }

        val expectedVector = readDecimalArray(c.getValue("expectedVector").jsonArray)
        val expectedConfidence = readDecimalArray(c.getValue("expectedConfidence").jsonArray)
        val expectedItems = c["expectedItems"]?.jsonPrimitive?.intOrNull ?: responses.size

        return GoldenCase(
            id = caseId,
            category = c.getValue("category").jsonPrimitive.content,
            expectedItems = expectedItems,
            vectorInput =
                PreviewAffinityVectorCalculator.Input(
                    assessmentVersionId = caseId,
                    orderedResponses = responses,
                    weightsByItemId = weightsByItem,
                ),
            confidenceInput =
                PreviewAffinityConfidenceCalculator.Input(
                    // Consistency pairs compare the participant's raw choices.
                    // Reverse-key transformation applies only to vector scoring.
                    orderedResponses = rawResponses,
                    weightsByItemId = weightsByItem,
                    qualityByItemId = qualityByItem,
                    consistencyPairs = pairs,
                    expectedItems = expectedItems,
                ),
            expectedVector = expectedVector,
            expectedConfidence = expectedConfidence,
        )
    }

    private fun readDecimalArray(arr: JsonArray): List<BigDecimal> = arr.map { BigDecimal(it.jsonPrimitive.content) }

    private fun findOnDisk(): Path {
        var directory = Paths.get(System.getProperty("user.dir")).toAbsolutePath()
        repeat(8) {
            val candidates =
                listOf(
                    directory.resolve("contracts/golden/affinity-vector-golden.json"),
                    directory.resolve("src/test/resources/golden/affinity-vector-golden.json"),
                    directory.resolve("feature-assessment/src/test/resources/golden/affinity-vector-golden.json"),
                )
            for (candidate in candidates) {
                if (Files.isRegularFile(candidate)) return candidate
            }
            directory = directory.parent ?: directory
        }
        throw IllegalStateException("affinity-vector-golden.json not found")
    }
}
