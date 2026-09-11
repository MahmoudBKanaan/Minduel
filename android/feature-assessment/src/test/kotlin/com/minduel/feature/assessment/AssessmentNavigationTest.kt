package com.minduel.feature.assessment

import org.junit.Assert.assertEquals
import org.junit.Test

class AssessmentNavigationTest {
    @Test fun serverOrderControlsReversibleProgress() {
        val orders = (1..100).toList()
        assertEquals(0, AssessmentNavigation.indexForNextOrder(orders, 1, 50))
        assertEquals(41, AssessmentNavigation.indexForNextOrder(orders, 42, 0))
        assertEquals(99, AssessmentNavigation.indexForNextOrder(orders, null, 120))
    }

    @Test fun emptyCatalogueIsSafe() {
        assertEquals(0, AssessmentNavigation.indexForNextOrder(emptyList(), 1, 0))
    }
}
