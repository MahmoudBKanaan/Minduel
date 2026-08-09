package com.minduel.feature.discovery
import com.minduel.core.model.ContentLanguage

data class CompetitionSummary(
    val competitionVersionId: String,
    val language: ContentLanguage,
    val reviewed: Boolean,
    val safetyClass: String,
) {
    init {
        require(competitionVersionId.isNotBlank())
        require(safetyClass.isNotBlank())
    }
}
