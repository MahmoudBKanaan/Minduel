package com.minduel.feature.assessment

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentAnswerTest {
    @Test
    fun onlySignedBinaryValuesAreValid() {
        assertTrue(AssessmentAnswer.isValid(-1))
        assertTrue(AssessmentAnswer.isValid(1))
        assertFalse(AssessmentAnswer.isValid(0))
        assertFalse(AssessmentAnswer.isValid(2))
    }
}
