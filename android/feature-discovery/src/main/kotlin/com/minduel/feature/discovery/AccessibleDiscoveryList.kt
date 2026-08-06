package com.minduel.feature.discovery

import com.minduel.core.model.ContentLanguage

/**
 * Linear accessible list equivalent for semantic-canvas discovery (ticket 2335 / KB §34).
 *
 * The spatial canvas remains available for sighted touch/gesture exploration; every canvas
 * capability must be reachable via this ordered list for TalkBack and keyboard/switch access.
 */
public data class DiscoveryListItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val language: ContentLanguage,
    val category: String,
    val difficulty: String? = null,
    val reviewed: Boolean,
    val safetyClass: String,
    /** Mirrors canvas position without requiring spatial navigation. */
    val canvasGroupId: String? = null,
    val canvasOrdinal: Int = 0,
) {
    init {
        require(id.isNotBlank())
        require(title.isNotBlank())
        require(category.isNotBlank())
        require(safetyClass.isNotBlank())
        require(canvasOrdinal >= 0)
    }
}

public enum class DiscoveryCapability {
    BROWSE_COMPETITIONS,
    SEARCH,
    FILTER_CATEGORY,
    FILTER_DIFFICULTY,
    OPEN_DETAIL,
    START_COMPETITION_QUEUE,
    SWITCH_LANGUAGE_CONTEXT,
}

/**
 * Projection from canvas state to a linear list that preserves all discovery capabilities.
 */
public object AccessibleDiscoveryList {
    public fun fromSummaries(
        items: List<CompetitionSummary>,
        titles: Map<String, String> = emptyMap(),
    ): List<DiscoveryListItem> =
        items
            .mapIndexed { index, summary ->
                DiscoveryListItem(
                    id = summary.competitionVersionId,
                    title = titles[summary.competitionVersionId] ?: summary.competitionVersionId,
                    language = summary.language,
                    category = summary.safetyClass,
                    reviewed = summary.reviewed,
                    safetyClass = summary.safetyClass,
                    canvasGroupId = summary.safetyClass,
                    canvasOrdinal = index,
                )
            }.sortedWith(compareBy({ it.canvasGroupId }, { it.canvasOrdinal }, { it.title }))

    public fun supports(capability: DiscoveryCapability): Boolean =
        when (capability) {
            DiscoveryCapability.BROWSE_COMPETITIONS,
            DiscoveryCapability.SEARCH,
            DiscoveryCapability.FILTER_CATEGORY,
            DiscoveryCapability.FILTER_DIFFICULTY,
            DiscoveryCapability.OPEN_DETAIL,
            DiscoveryCapability.START_COMPETITION_QUEUE,
            DiscoveryCapability.SWITCH_LANGUAGE_CONTEXT,
            -> true
        }

    public fun allCapabilities(): Set<DiscoveryCapability> = DiscoveryCapability.entries.toSet()

    public fun filter(
        items: List<DiscoveryListItem>,
        query: String? = null,
        category: String? = null,
        difficulty: String? = null,
        language: ContentLanguage? = null,
    ): List<DiscoveryListItem> {
        val q = query?.trim()?.lowercase().orEmpty()
        return items.filter { item ->
            (q.isEmpty() || item.title.lowercase().contains(q) || item.id.lowercase().contains(q)) &&
                (category == null || item.category.equals(category, ignoreCase = true)) &&
                (difficulty == null || item.difficulty.equals(difficulty, ignoreCase = true)) &&
                (language == null || item.language == language)
        }
    }
}
