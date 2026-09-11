package com.minduel.core.designsystem.a11y

/**
 * Status, result, connection quality, warning and error must never rely on colour alone
 * (ticket 2340 / KB §34 / WCAG 1.4.1).
 */
public enum class StatusKind {
    SUCCESS,
    INFO,
    WARNING,
    ERROR,
    NEUTRAL,
    CONNECTION_GOOD,
    CONNECTION_DEGRADED,
    CONNECTION_POOR,
    RESULT_WIN,
    RESULT_LOSS,
    RESULT_TIE,
}

public data class StatusPresentation(
    val kind: StatusKind,
    /** Required non-colour cue: icon glyph token or text label key. */
    val iconToken: String,
    val textLabelKey: String,
    /** Optional pattern/shape for charts (never colour-only). */
    val patternToken: String? = null,
    val colourToken: String,
) {
    init {
        require(iconToken.isNotBlank()) { "status requires an icon token" }
        require(textLabelKey.isNotBlank()) { "status requires a text label" }
        require(colourToken.isNotBlank())
    }

    @Suppress("FunctionOnlyReturningConstant") // This invariant is intentionally exposed as a query for policy checks.
    public fun usesColourAlone(): Boolean = false
}

public object NonColorStatusSemantics {
    public fun presentation(kind: StatusKind): StatusPresentation =
        when (kind) {
            StatusKind.SUCCESS ->
                StatusPresentation(kind, "icon.check", "status.success", null, "md-success")
            StatusKind.INFO ->
                StatusPresentation(kind, "icon.info", "status.info", null, "md-info")
            StatusKind.WARNING ->
                StatusPresentation(kind, "icon.warning", "status.warning", "pattern.diagonal", "md-warning")
            StatusKind.ERROR ->
                StatusPresentation(kind, "icon.error", "status.error", "pattern.cross", "md-error")
            StatusKind.NEUTRAL ->
                StatusPresentation(kind, "icon.dot", "status.neutral", null, "md-on-surface-variant")
            StatusKind.CONNECTION_GOOD ->
                StatusPresentation(kind, "icon.signal_3", "status.connection_good", null, "md-success")
            StatusKind.CONNECTION_DEGRADED ->
                StatusPresentation(kind, "icon.signal_2", "status.connection_degraded", "pattern.dots", "md-warning")
            StatusKind.CONNECTION_POOR ->
                StatusPresentation(kind, "icon.signal_1", "status.connection_poor", "pattern.sparse", "md-error")
            StatusKind.RESULT_WIN ->
                StatusPresentation(kind, "icon.trophy", "result.win", null, "md-success")
            StatusKind.RESULT_LOSS ->
                StatusPresentation(kind, "icon.flag", "result.loss", null, "md-on-surface-variant")
            StatusKind.RESULT_TIE ->
                StatusPresentation(kind, "icon.balance", "result.tie", null, "md-info")
        }

    public fun allKindsProvideNonColorCue(): Boolean =
        StatusKind.entries.all { kind ->
            val p = presentation(kind)
            p.iconToken.isNotBlank() && p.textLabelKey.isNotBlank() && !p.usesColourAlone()
        }
}
