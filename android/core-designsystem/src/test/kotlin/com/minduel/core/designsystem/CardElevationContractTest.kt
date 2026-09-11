package com.minduel.core.designsystem

import java.nio.file.Path
import kotlin.io.path.readText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardElevationContractTest {
    @Test
    fun elevationUsesARealShadowInsteadOfAnOutline() {
        val source = Path.of("src/main/kotlin/com/minduel/core/designsystem/MinduelElevation.kt").readText()

        assertTrue(source.contains("return shadow("))
        assertFalse(source.contains("return border("))
    }

    @Test
    fun sharedCardsUseHighRadiusAndHighElevationWithoutBorders() {
        val source = Path.of("src/main/kotlin/com/minduel/core/designsystem/MinduelScreenComponents.kt").readText()
        val card = source.substringAfter("public fun MinduelCard(").substringBefore("\n@Composable", "")

        assertTrue(card.contains("minduelElevation(8.dp, RoundedCornerShape(32.dp)"))
        assertTrue(card.contains("background(MinduelPalette.Card, RoundedCornerShape(32.dp))"))
        assertFalse(card.contains(".border("))
    }
}
