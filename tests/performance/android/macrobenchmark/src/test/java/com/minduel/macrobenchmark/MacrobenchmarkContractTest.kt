package com.minduel.macrobenchmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Structural unit tests for macrobenchmark contract (ticket 2250).
 * Does not run device benchmarks.
 */
class MacrobenchmarkContractTest {

    @Test
    fun targetPackageIsProductionApp() {
        assertEquals("com.minduel.app", MinduelMacrobenchmarks.TARGET_PACKAGE)
    }

    @Test
    fun iterationsArePositive() {
        assertTrue(MinduelMacrobenchmarks.ITERATIONS >= 1)
    }

    @Test
    fun requiredBenchmarkMethodsExist() {
        val methods = MinduelMacrobenchmarks::class.java.declaredMethods.map { it.name }.toSet()
        assertTrue(methods.contains("coldStart"))
        assertTrue(methods.contains("warmStart"))
        assertTrue(methods.contains("semanticCanvasRendering"))
        assertTrue(methods.contains("assessmentScrolling"))
        assertTrue(methods.contains("battleStateRecomposition"))
    }
}
