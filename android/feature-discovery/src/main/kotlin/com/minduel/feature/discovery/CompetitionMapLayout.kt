package com.minduel.feature.discovery

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max

internal data class CompetitionMapNode(
    val itemIndex: Int,
    val centerX: Float,
    val centerY: Float,
    val diameter: Float,
    val colorIndex: Int,
    val shapeVariant: Int,
)

/** Stable spatial layout and graph coloring for the zoomable competition map. */
internal object CompetitionMapLayout {
    const val WIDTH: Float = 720f
    const val COLOR_COUNT: Int = 8

    private val columnCenters = floatArrayOf(120f, 360f, 600f)
    private val diameters = floatArrayOf(188f, 244f, 190f, 214f, 176f, 206f, 252f, 192f, 216f)

    fun height(itemCount: Int): Float {
        val rows = ceil(itemCount.coerceAtLeast(1) / 3f)
        return max(1_350f, 260f + rows * 232f)
    }

    fun nodes(keys: List<String>): List<CompetitionMapNode> {
        val nodes = mutableListOf<CompetitionMapNode>()
        keys.forEachIndexed { index, key ->
            val column = index % 3
            val row = index / 3
            val hash = key.hashCode() and Int.MAX_VALUE
            val xJitter = ((hash % 37) - 18).toFloat()
            val yJitter = (((hash / 37) % 25) - 12).toFloat()
            val stagger = if (row % 2 == 0) 0f else if (column == 1) 22f else -12f
            val diameter = diameters[index % diameters.size]
            val uncolored =
                CompetitionMapNode(
                    itemIndex = index,
                    centerX = columnCenters[column] + xJitter + stagger,
                    centerY = 126f + row * 232f + yJitter,
                    diameter = diameter,
                    colorIndex = 0,
                    shapeVariant = hash % 4,
                )
            val neighborColors =
                nodes
                    .filter { areNeighbors(it, uncolored) }
                    .mapTo(mutableSetOf()) { it.colorIndex }
            val randomStart = hash % COLOR_COUNT
            val color = (0 until COLOR_COUNT).firstNotNullOf { attempt ->
                ((randomStart + attempt) % COLOR_COUNT).takeUnless(neighborColors::contains)
            }
            nodes += uncolored.copy(colorIndex = color)
        }
        return nodes
    }

    fun areNeighbors(
        first: CompetitionMapNode,
        second: CompetitionMapNode,
    ): Boolean {
        val distance = hypot(first.centerX - second.centerX, first.centerY - second.centerY)
        return distance <= (first.diameter + second.diameter) / 2f + 42f
    }
}
