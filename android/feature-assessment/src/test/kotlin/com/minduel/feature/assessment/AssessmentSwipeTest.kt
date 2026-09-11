package com.minduel.feature.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssessmentSwipeTest {
    @Test
    fun leftSwipeAnswersNo() {
        assertEquals(-1, AssessmentSwipe.answerForOffset(offset = -80f, threshold = 64f))
    }

    @Test
    fun rightSwipeAnswersYes() {
        assertEquals(1, AssessmentSwipe.answerForOffset(offset = 80f, threshold = 64f))
    }

    @Test
    fun shortDragDoesNotAnswer() {
        assertNull(AssessmentSwipe.answerForOffset(offset = 40f, threshold = 64f))
    }
}
