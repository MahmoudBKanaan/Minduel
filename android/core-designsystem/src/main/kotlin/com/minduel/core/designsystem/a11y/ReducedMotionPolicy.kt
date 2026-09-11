package com.minduel.core.designsystem.a11y

/**
 * Reduced-motion behaviour (ticket 2339 / KB §34).
 * Disables decorative motion for canvas zoom, score reveal, result animation and loading
 * while preserving non-animated state feedback.
 */
public object ReducedMotionPolicy {
    public enum class MotionKind {
        CANVAS_ZOOM,
        SCORE_REVEAL,
        RESULT_ANIMATION,
        LOADING_TRANSITION,
        /** State feedback that must remain (opacity/text/icon), never fully removed. */
        STATE_FEEDBACK,
    }

    public data class MotionSpec(
        val kind: MotionKind,
        val animatedWhenMotionOk: Boolean,
        /** Always true for STATE_FEEDBACK. */
        val retainsStateFeedback: Boolean,
        val reducedDurationMs: Int,
        val fullDurationMs: Int,
    )

    public fun specs(): Map<MotionKind, MotionSpec> =
        mapOf(
            MotionKind.CANVAS_ZOOM to
                MotionSpec(MotionKind.CANVAS_ZOOM, true, true, reducedDurationMs = 0, fullDurationMs = 280),
            MotionKind.SCORE_REVEAL to
                MotionSpec(MotionKind.SCORE_REVEAL, true, true, reducedDurationMs = 0, fullDurationMs = 400),
            MotionKind.RESULT_ANIMATION to
                MotionSpec(MotionKind.RESULT_ANIMATION, true, true, reducedDurationMs = 0, fullDurationMs = 500),
            MotionKind.LOADING_TRANSITION to
                MotionSpec(MotionKind.LOADING_TRANSITION, true, true, reducedDurationMs = 0, fullDurationMs = 200),
            MotionKind.STATE_FEEDBACK to
                MotionSpec(MotionKind.STATE_FEEDBACK, false, true, reducedDurationMs = 0, fullDurationMs = 0),
        )

    /**
     * @param systemReducedMotion from accessibility settings / prefers-reduced-motion
     * @param userReduceMotion from [AccessibilitySettings.reduceMotion]
     */
    public fun shouldAnimate(kind: MotionKind, systemReducedMotion: Boolean, userReduceMotion: Boolean): Boolean {
        val reducedMotion = systemReducedMotion || userReduceMotion
        return kind != MotionKind.STATE_FEEDBACK &&
            !reducedMotion &&
            specs().getValue(kind).animatedWhenMotionOk
    }

    public fun durationMs(kind: MotionKind, systemReducedMotion: Boolean, userReduceMotion: Boolean): Int {
        val spec = specs().getValue(kind)
        return if (shouldAnimate(kind, systemReducedMotion, userReduceMotion)) {
            spec.fullDurationMs
        } else {
            spec.reducedDurationMs
        }
    }

    public fun retainsStateFeedback(kind: MotionKind): Boolean = specs().getValue(kind).retainsStateFeedback
}
