package com.minduel.feature.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentDiamondWrappingTest {
    @Test fun wrapping_preserves_every_word_and_keeps_each_line_inside_its_slice() {
        val source = "On a free evening, would you rather try an unfamiliar subject than return to a familiar interest?"
        val words = source.split(" ")
        val widths = listOf(10f, 17f, 24f, 30f, 24f, 17f, 10f)
        val result = requireNotNull(AssessmentDiamondWrapping.wrap(words, widths, words.map { it.length.toFloat() }, 1f))
        assertEquals(source, result.replace('\n', ' '))
        val lines = result.lines()
        assertEquals(widths.size, lines.size)
        assertTrue(lines.indices.all { lines[it].length <= widths[it] })
    }

    @Test fun impossible_widths_never_drop_or_truncate_words() {
        assertNull(AssessmentDiamondWrapping.wrap(listOf("unfamiliar"), listOf(3f), listOf(10f), 1f))
        assertNull(AssessmentDiamondWrapping.wrap(listOf("one"), listOf(10f, 10f), listOf(3f), 1f))
    }
}
