package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage

/**
 * Screenshot / golden matrix for font scale × layout direction (ticket 2346 / KB §8.6).
 *
 * Scales: default (1.0), 1.3×, maximum supported (2.0).
 * Directions: LTR (English) and RTL (Arabic).
 */
public data class FontScaleGoldenCase(
    public val id: String,
    public val fontScale: Float,
    public val language: ContentLanguage,
    public val layoutLabel: String,
    public val screen: MinduelScreen,
) {
    public val evidencePath: String
        get() =
            "build/evidence/android-ui/font-scale/" +
                "${screen.id}_${layoutLabel}_scale-${formatScale(fontScale)}.png"

    private fun formatScale(scale: Float): String =
        if (scale == scale.toInt().toFloat()) {
            scale.toInt().toString()
        } else {
            scale.toString().replace('.', 'p')
        }
}

public object FontScaleGoldenMatrix {
    public val SCALES: List<Float> = listOf(1.0f, 1.3f, FontScaleLayoutPolicy.MAX_FONT_SCALE)

    /** Representative screens covering first-run, battle, safety, privacy chrome. */
    public val GOLDEN_SCREENS: List<MinduelScreen> =
        listOf(
            MinduelScreen.S02,
            MinduelScreen.S08,
            MinduelScreen.S10,
            MinduelScreen.S15,
            MinduelScreen.S18,
            MinduelScreen.S20,
            MinduelScreen.S23,
            MinduelScreen.S24,
        )

    public fun allCases(): List<FontScaleGoldenCase> {
        val cases = mutableListOf<FontScaleGoldenCase>()
        for (screen in GOLDEN_SCREENS) {
            for (scale in SCALES) {
                cases +=
                    FontScaleGoldenCase(
                        id = "${screen.id}-ltr-$scale",
                        fontScale = scale,
                        language = ContentLanguage.ENGLISH,
                        layoutLabel = "LTR",
                        screen = screen,
                    )
                cases +=
                    FontScaleGoldenCase(
                        id = "${screen.id}-rtl-$scale",
                        fontScale = scale,
                        language = ContentLanguage.ARABIC,
                        layoutLabel = "RTL",
                        screen = screen,
                    )
            }
        }
        return cases
    }

    public fun assertLayoutSafe(case: FontScaleGoldenCase, viewportHeightDp: Float = 720f): Boolean {
        require(FontScaleLayoutPolicy.isSupportedFontScale(case.fontScale))
        val minTarget = FontScaleLayoutPolicy.minInteractiveSize(case.fontScale).value
        if (minTarget < 48f) {
            return false
        }
        val chrome = FontScaleLayoutPolicy.safetyChromeMinHeight(case.fontScale, 4).value
        // Full phone viewport must fit safety chrome + content band without clipping.
        return chrome + 48f * case.fontScale <= viewportHeightDp &&
            !FontScaleLayoutPolicy.wouldClipSafetyControls(viewportHeightDp, case.fontScale, 4)
    }
}
