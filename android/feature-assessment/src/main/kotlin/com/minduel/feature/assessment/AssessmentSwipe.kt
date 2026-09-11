package com.minduel.feature.assessment

import kotlin.math.abs

/** Maps the physical swipe direction shown in the assessment artwork to its binary answer. */
internal object AssessmentSwipe {
    fun answerForOffset(
        offset: Float,
        threshold: Float,
    ): Int? =
        when {
            threshold <= 0f || abs(offset) < threshold -> null
            offset < 0f -> AssessmentAnswer.NO
            else -> AssessmentAnswer.YES
        }
}
