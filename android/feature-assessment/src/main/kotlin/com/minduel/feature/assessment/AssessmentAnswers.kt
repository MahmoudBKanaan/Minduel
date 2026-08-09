@file:Suppress("PropertyName") // Wire answer constants retain their canonical domain names.

package com.minduel.feature.assessment

data class AssessmentAnswers(
    val assessmentVersionId: String,
    val answers: List<Boolean>,
) {
    init {
        require(assessmentVersionId.isNotBlank())
        require(
            answers.size == AnswerCount,
        )
    }

    companion object {
        const val AnswerCount = 100
    }
}
