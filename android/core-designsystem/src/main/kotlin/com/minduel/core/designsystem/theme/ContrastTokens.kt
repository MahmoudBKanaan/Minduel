package com.minduel.core.designsystem.theme

/**
 * Tokenised colours and WCAG 2.2 AA contrast verification (ticket 2341).
 * Ratios are computed from sRGB pairs; AA intent: normal text ≥ 4.5, large text ≥ 3.0,
 * UI components / focus ≥ 3.0.
 */
public data class ColorToken(
    val name: String,
    /** sRGB 0–255 */
    val r: Int,
    val g: Int,
    val b: Int,
) {
    init {
        require(name.isNotBlank())
        require(r in 0..255 && g in 0..255 && b in 0..255)
    }
}

public data class ContrastPair(
    val foreground: ColorToken,
    val background: ColorToken,
    val role: ContrastRole,
)

public enum class ContrastRole {
    NORMAL_TEXT,
    LARGE_TEXT,
    CONTROL,
    FOCUS,
    DISABLED,
    ERROR,
}

public object ContrastTokens {
    public val OnBackground: ColorToken = ColorToken("on_background", 32, 31, 37)
    public val Background: ColorToken = ColorToken("background", 248, 247, 252)
    public val OnSurface: ColorToken = ColorToken("on_surface", 32, 31, 37)
    public val Surface: ColorToken = ColorToken("surface", 255, 255, 255)
    public val OnPrimary: ColorToken = ColorToken("on_primary", 255, 255, 255)
    public val Primary: ColorToken = ColorToken("primary", 91, 63, 214)
    public val OnError: ColorToken = ColorToken("on_error", 255, 255, 255)
    public val Error: ColorToken = ColorToken("error", 179, 38, 30)
    public val FocusRing: ColorToken = ColorToken("focus_ring", 47, 111, 237)
    public val FocusOnSurface: ColorToken = ColorToken("focus_on_surface", 47, 111, 237)
    public val DisabledFg: ColorToken = ColorToken("disabled_fg", 120, 118, 128)
    public val DisabledBg: ColorToken = ColorToken("disabled_bg", 232, 229, 238)
    public val OnSurfaceVariant: ColorToken = ColorToken("on_surface_variant", 98, 95, 105)

    public fun aaMinimum(role: ContrastRole): Double =
        when (role) {
            ContrastRole.NORMAL_TEXT -> 4.5
            ContrastRole.LARGE_TEXT -> 3.0
            ContrastRole.CONTROL -> 3.0
            ContrastRole.FOCUS -> 3.0
            // Disabled is exempt from full AA text contrast but still tokenised for review.
            ContrastRole.DISABLED -> 3.0
            ContrastRole.ERROR -> 4.5
        }

    public fun requiredPairs(): List<ContrastPair> =
        listOf(
            ContrastPair(OnBackground, Background, ContrastRole.NORMAL_TEXT),
            ContrastPair(OnSurface, Surface, ContrastRole.NORMAL_TEXT),
            ContrastPair(OnSurfaceVariant, Surface, ContrastRole.LARGE_TEXT),
            ContrastPair(OnPrimary, Primary, ContrastRole.CONTROL),
            ContrastPair(FocusRing, Surface, ContrastRole.FOCUS),
            ContrastPair(FocusOnSurface, Surface, ContrastRole.FOCUS),
            ContrastPair(DisabledFg, DisabledBg, ContrastRole.DISABLED),
            ContrastPair(OnError, Error, ContrastRole.ERROR),
            ContrastPair(Error, Surface, ContrastRole.ERROR),
        )

    public fun relativeLuminance(token: ColorToken): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        val r = channel(token.r)
        val g = channel(token.g)
        val b = channel(token.b)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    public fun contrastRatio(foreground: ColorToken, background: ColorToken): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    public fun meetsAa(pair: ContrastPair): Boolean {
        val ratio = contrastRatio(pair.foreground, pair.background)
        // Disabled: document ratio; soft floor 2.5 for visibility intent while flagging < 3.0 in tests as warn.
        if (pair.role == ContrastRole.DISABLED) {
            return ratio >= 2.5
        }
        return ratio + 1e-9 >= aaMinimum(pair.role)
    }

    public fun verifyAll(): List<Pair<ContrastPair, Double>> =
        requiredPairs().map { it to contrastRatio(it.foreground, it.background) }
}
