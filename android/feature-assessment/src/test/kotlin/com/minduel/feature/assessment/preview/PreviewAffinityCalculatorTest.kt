package com.minduel.feature.assessment.preview

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewAffinityCalculatorTest {
    private val vectorCalculator = PreviewAffinityVectorCalculator()
    private val confidenceCalculator = PreviewAffinityConfidenceCalculator()

    @Test
    fun previewResultsAreExplicitlyNonAuthoritative() {
        val itemId = "item-1"
        val input = PreviewAffinityVectorCalculator.Input(
            assessmentVersionId = "preview",
            orderedResponses = listOf(
                PreviewAffinityVectorCalculator.OrderedResponse(itemId, 1, 1),
            ),
            weightsByItemId = mapOf(
                itemId to listOf(
                    PreviewAffinityVectorCalculator.ItemWeight(itemId, 1, BigDecimal.ONE),
                ),
            ),
        )
        val result = vectorCalculator.calculate(input)
        assertFalse(result.authoritative)
        assertTrue(result.label.contains("NON_AUTHORITATIVE"))
        assertEquals(PreviewVectorPrecision.NON_AUTHORITATIVE_LABEL, result.label)
    }

    @Test
    fun formulaExampleAndZeroDenominator() {
        val a = "a"
        val b = "b"
        val input = PreviewAffinityVectorCalculator.Input(
            assessmentVersionId = "v",
            orderedResponses = listOf(
                PreviewAffinityVectorCalculator.OrderedResponse(a, 1, 1),
                PreviewAffinityVectorCalculator.OrderedResponse(b, 2, 1),
            ),
            weightsByItemId = mapOf(
                a to listOf(PreviewAffinityVectorCalculator.ItemWeight(a, 1, BigDecimal.ONE)),
                b to listOf(PreviewAffinityVectorCalculator.ItemWeight(b, 1, BigDecimal.ONE)),
            ),
        )
        val values = vectorCalculator.calculate(input).values
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(values[0]))
        assertEquals(0, BigDecimal.ZERO.setScale(6).compareTo(values[1]))

        val zero = PreviewAffinityVectorCalculator.Input(
            assessmentVersionId = "z",
            orderedResponses = listOf(
                PreviewAffinityVectorCalculator.OrderedResponse(a, 1, 1),
            ),
            weightsByItemId = mapOf(
                a to listOf(PreviewAffinityVectorCalculator.ItemWeight(a, 1, BigDecimal.ZERO)),
            ),
        )
        assertEquals(0, PreviewVectorPrecision.zeroPersisted().compareTo(vectorCalculator.calculate(zero).values[0]))
    }

    @Test
    fun confidencePreviewUsesKbCoefficientsAndNonAuthoritativeLabel() {
        val a = "a"
        val b = "b"
        val conf = confidenceCalculator.calculate(
            PreviewAffinityConfidenceCalculator.Input(
                orderedResponses = listOf(
                    PreviewAffinityVectorCalculator.OrderedResponse(a, 1, 1),
                    PreviewAffinityVectorCalculator.OrderedResponse(b, 2, 1),
                ),
                weightsByItemId = mapOf(
                    a to listOf(PreviewAffinityVectorCalculator.ItemWeight(a, 1, BigDecimal.ONE)),
                    b to listOf(PreviewAffinityVectorCalculator.ItemWeight(b, 1, BigDecimal.ONE)),
                ),
                qualityByItemId = mapOf(a to BigDecimal.ONE, b to BigDecimal.ONE),
                expectedItems = 2,
            ),
        )
        assertFalse(conf.authoritative)
        assertTrue(conf.label.contains("NON_AUTHORITATIVE"))
        assertEquals(0, BigDecimal.ONE.setScale(6).compareTo(conf.values[0]))
    }

    @Test
    fun goldenFixtureLoaderLabelsPackNonAuthoritative() {
        val pack = GoldenAffinityFixtureLoader.loadFromClasspath()
        assertTrue(pack.caseCount >= 50)
        assertEquals("DECIMAL64", pack.intermediateMathContext)
        assertEquals(6, pack.persistedScale)
        assertEquals("HALF_EVEN", pack.persistedRounding)
        assertTrue(pack.nonAuthoritativeLabel.contains("NON_AUTHORITATIVE"))
    }
}
