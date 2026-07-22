package com.minduel.feature.assessment

import com.minduel.feature.assessment.preview.GoldenAffinityFixtureLoader
import com.minduel.feature.assessment.preview.PreviewAffinityConfidenceCalculator
import com.minduel.feature.assessment.preview.PreviewAffinityVectorCalculator
import com.minduel.feature.assessment.preview.PreviewVectorPrecision
import java.math.MathContext
import java.math.RoundingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Cross-platform golden lock: Android preview calculators must match backend
 * `contracts/golden/affinity-vector-golden.json` at exact six-decimal HALF_EVEN equality.
 * Results remain non-authoritative client previews.
 */
class CrossPlatformGoldenVectorTest {
    private lateinit var pack: GoldenAffinityFixtureLoader.GoldenPack
    private val vectorCalculator = PreviewAffinityVectorCalculator()
    private val confidenceCalculator = PreviewAffinityConfidenceCalculator()

    @Before
    fun loadGolden() {
        pack = GoldenAffinityFixtureLoader.loadFromClasspath()
    }

    @Test
    fun goldenMetadataMatchesNormativePrecision() {
        assertEquals("DECIMAL64", pack.intermediateMathContext)
        assertEquals(6, pack.persistedScale)
        assertEquals("HALF_EVEN", pack.persistedRounding)
        assertEquals(MathContext.DECIMAL64, PreviewVectorPrecision.INTERMEDIATE)
        assertEquals(RoundingMode.HALF_EVEN, PreviewVectorPrecision.PERSISTED_ROUNDING)
        assertTrue(pack.caseCount >= 50)
        assertTrue(pack.nonAuthoritativeLabel.contains("NON_AUTHORITATIVE"))
    }

    @Test
    fun backendGoldenValuesEqualAndroidPreviewAtExactSixDecimals() {
        var matched = 0
        for (golden in pack.cases) {
            val actualVector = vectorCalculator.calculate(golden.vectorInput)
            val actualConfidence = confidenceCalculator.calculate(golden.confidenceInput)

            assertFalse(actualVector.authoritative)
            assertFalse(actualConfidence.authoritative)
            assertEquals(PreviewVectorPrecision.NON_AUTHORITATIVE_LABEL, actualVector.label)

            assertEquals(32, actualVector.values.size)
            assertEquals(32, actualConfidence.values.size)
            for (d in 0 until 32) {
                val expectedV = golden.expectedVector[d].toPlainString()
                val expectedC = golden.expectedConfidence[d].toPlainString()
                val actualV = actualVector.values[d].toPlainString()
                val actualC = actualConfidence.values[d].toPlainString()
                assertEquals("case=${golden.id} vector[${d + 1}]", expectedV, actualV)
                assertEquals("case=${golden.id} confidence[${d + 1}]", expectedC, actualC)
                assertEquals(0, golden.expectedVector[d].compareTo(actualVector.values[d]))
                assertEquals(0, golden.expectedConfidence[d].compareTo(actualConfidence.values[d]))
            }
            matched++
        }
        assertEquals(pack.caseCount, matched)
        assertTrue(matched >= 50)
    }

    @Test
    fun goldenCoversRequiredScenarioFamilies() {
        val categories = pack.cases.map { it.category }.toSet()
        listOf(
            "all-A",
            "all-B",
            "alternating",
            "reverse-keys",
            "contradictions",
            "missing-denominator",
            "random-seeded",
        ).forEach { required ->
            assertTrue("missing category $required", categories.contains(required))
        }
    }
}
