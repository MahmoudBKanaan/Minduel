package com.minduel.feature.assessment

/** Canonical signed values required by the assessment API and affinity-vector model. */
public object AssessmentAnswer {
    public const val NO: Int = -1
    public const val YES: Int = 1

    public fun isValid(value: Int): Boolean = value == NO || value == YES
}
