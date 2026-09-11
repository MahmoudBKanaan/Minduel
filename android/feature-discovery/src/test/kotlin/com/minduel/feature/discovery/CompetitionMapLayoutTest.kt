package com.minduel.feature.discovery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitionMapLayoutTest {
    private val ids = List(48) { index -> "competition-$index" }

    @Test
    fun layoutIsStableForTheSameCatalogue() {
        assertEquals(CompetitionMapLayout.nodes(ids), CompetitionMapLayout.nodes(ids))
    }

    @Test
    fun neighboringCompetitionsNeverShareAColor() {
        val nodes = CompetitionMapLayout.nodes(ids)
        nodes.forEachIndexed { index, first ->
            nodes.drop(index + 1).forEach { second ->
                if (CompetitionMapLayout.areNeighbors(first, second)) {
                    assertNotEquals(first.colorIndex, second.colorIndex)
                }
            }
        }
    }

    @Test
    fun everyCompetitionReceivesAValidMapNode() {
        val nodes = CompetitionMapLayout.nodes(ids)
        assertEquals(ids.size, nodes.size)
        assertTrue(nodes.all { it.colorIndex in 0 until CompetitionMapLayout.COLOR_COUNT })
        assertTrue(nodes.all { it.centerX in 0f..CompetitionMapLayout.WIDTH })
    }
}
