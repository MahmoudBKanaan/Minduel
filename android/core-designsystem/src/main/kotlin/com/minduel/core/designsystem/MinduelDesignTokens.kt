package com.minduel.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.minduel.core.designsystem.theme.ContrastTokens
import com.minduel.core.model.ContentLanguage

public val MinduelEnglishFontFamily: FontFamily = FontFamily(
    Font(R.font.girls_marks, FontWeight.Normal),
    Font(R.font.girls_marks, FontWeight.Medium),
    Font(R.font.girls_marks, FontWeight.SemiBold),
    Font(R.font.girls_marks, FontWeight.Bold),
)

public val MinduelArabicFontFamily: FontFamily = FontFamily(
    Font(R.font.ge_ss_two_medium, FontWeight.Normal),
    Font(R.font.ge_ss_two_medium, FontWeight.Medium),
    Font(R.font.ge_ss_two_medium, FontWeight.SemiBold),
    Font(R.font.ge_ss_two_medium, FontWeight.Bold),
)

public val LocalMinduelFontFamily: ProvidableCompositionLocal<FontFamily> =
    staticCompositionLocalOf { MinduelEnglishFontFamily }

internal fun languageFontScaleMultiplier(language: ContentLanguage): Float =
    if (language == ContentLanguage.ARABIC) 0.9f else 1f

public object MinduelDesignTokens {
    /** Ticket 2336 — WCAG / platform minimum interactive target. */
    public const val MinimumTouchTargetDp: Int = 48

    /** Admin-web CSS px parity for accessible targets. */
    public const val MinimumAdminTargetCssPx: Int = 44

    public val contrast: ContrastTokens
        get() = ContrastTokens
}

@Composable
public fun MinduelTheme(
    language: ContentLanguage = ContentLanguage.ENGLISH,
    content: @Composable () -> Unit,
): Unit {
    val systemDensity = LocalDensity.current
    val fontFamily = if (language == ContentLanguage.ARABIC) {
        MinduelArabicFontFamily
    } else {
        MinduelEnglishFontFamily
    }
    val languageDensity =
        Density(
            density = systemDensity.density,
            fontScale = systemDensity.fontScale * languageFontScaleMultiplier(language),
        )
    CompositionLocalProvider(
        LocalMinduelFontFamily provides fontFamily,
        LocalDensity provides languageDensity,
    ) {
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = MinduelPalette.PrimaryBlue,
                onPrimary = Color.White,
                secondary = MinduelPalette.Teal,
                onSecondary = Color.White,
                tertiary = MinduelPalette.Green,
                background = MinduelPalette.Background,
                onBackground = MinduelPalette.Ink,
                surface = MinduelPalette.Card,
                onSurface = MinduelPalette.Ink,
                error = Color(0xFFB3261E),
            ),
            typography = minduelTypography(fontFamily),
            content = content,
        )
    }
}

private fun minduelTypography(fontFamily: FontFamily): Typography {
    val defaults = Typography()
    fun TextStyle.withMinduelFont(): TextStyle = copy(fontFamily = fontFamily)
    return Typography(
        displayLarge = defaults.displayLarge.withMinduelFont(),
        displayMedium = defaults.displayMedium.withMinduelFont(),
        displaySmall = defaults.displaySmall.withMinduelFont(),
        headlineLarge = defaults.headlineLarge.withMinduelFont(),
        headlineMedium = defaults.headlineMedium.withMinduelFont(),
        headlineSmall = defaults.headlineSmall.withMinduelFont(),
        titleLarge = defaults.titleLarge.withMinduelFont(),
        titleMedium = defaults.titleMedium.withMinduelFont(),
        titleSmall = defaults.titleSmall.withMinduelFont(),
        bodyLarge = defaults.bodyLarge.withMinduelFont(),
        bodyMedium = defaults.bodyMedium.withMinduelFont(),
        bodySmall = defaults.bodySmall.withMinduelFont(),
        labelLarge = defaults.labelLarge.withMinduelFont(),
        labelMedium = defaults.labelMedium.withMinduelFont(),
        labelSmall = defaults.labelSmall.withMinduelFont(),
    )
}
