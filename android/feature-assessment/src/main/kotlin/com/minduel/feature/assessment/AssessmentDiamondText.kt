package com.minduel.feature.assessment

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelPalette
import kotlin.math.abs
import kotlin.math.sqrt

/** Wrap complete words into the available width of each horizontal slice of a diamond. */
internal object AssessmentDiamondWrapping {
    fun wrap(words: List<String>, widths: List<Float>, wordWidths: List<Float>, spaceWidth: Float): String? {
        if (words.isEmpty() || words.size != wordWidths.size || widths.any { it <= 0f }) return null
        data class Fit(val cost: Float, val lines: List<String>)
        val cache = mutableMapOf<Pair<Int, Int>, Fit?>()
        fun fit(row: Int, start: Int): Fit? {
            if (row == widths.size) return if (start == words.size) Fit(0f, emptyList()) else null
            if (words.size - start < widths.size - row) return null
            val key = row to start
            if (cache.containsKey(key)) return cache[key]
            var best: Fit? = null
            var used = 0f
            for (end in start until words.size) {
                used += wordWidths[end] + if (end > start) spaceWidth else 0f
                if (used > widths[row]) break
                val tail = fit(row + 1, end + 1) ?: continue
                val spare = (widths[row] - used) / widths[row]
                val cost = spare * spare + tail.cost
                if (best == null || cost < best.cost) {
                    best = Fit(cost, listOf(words.subList(start, end + 1).joinToString(" ")) + tail.lines)
                }
            }
            cache[key] = best
            return best
        }
        return fit(0, 0)?.lines?.joinToString("\n")
    }
}

@Composable
internal fun AssessmentDiamondText(wording: String, cardSize: Dp, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val family = LocalMinduelFontFamily.current
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val layout = remember(wording, cardSize, density.density, density.fontScale, family) {
        val words = wording.trim().split(Regex("\\s+"))
        val radius = with(density) { cardSize.toPx() / sqrt(2f) - 20.dp.toPx() }
        var result: Pair<String, Int>? = null
        for (fontSize in 26 downTo 18) {
            val style = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = fontSize.sp)
            val wordWidths = words.map { measurer.measure(it, style).size.width.toFloat() }
            val space = measurer.measure(" ", style).size.width.toFloat()
            val lineHeight = with(density) { (fontSize * 1.22f).sp.toPx() }
            for (rows in 3..10) {
                val widths = (0 until rows).map { row ->
                    val y = (row - (rows - 1) / 2f) * lineHeight
                    2f * (radius - abs(y) - lineHeight / 2f)
                }
                val text = AssessmentDiamondWrapping.wrap(words, widths, wordWidths, space)
                if (text != null) { result = text to fontSize; break }
            }
            if (result != null) break
        }
        result ?: (wording to 18)
    }
    Text(layout.first, modifier = modifier, color = MinduelPalette.PrimaryBlue,
        fontFamily = family, fontWeight = FontWeight.Bold,
        fontSize = layout.second.sp, lineHeight = (layout.second * 1.22f).sp,
        textAlign = TextAlign.Center)
}
