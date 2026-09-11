package com.minduel.core.designsystem.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2339. */
class ReducedMotionPolicyTest {
    @Test
    fun disablesDecorativeMotionButKeepsStateFeedback() {
        assertFalse(
            ReducedMotionPolicy.shouldAnimate(
                ReducedMotionPolicy.MotionKind.CANVAS_ZOOM,
                systemReducedMotion = true,
                userReduceMotion = false,
            ),
        )
        assertFalse(
            ReducedMotionPolicy.shouldAnimate(
                ReducedMotionPolicy.MotionKind.SCORE_REVEAL,
                systemReducedMotion = false,
                userReduceMotion = true,
            ),
        )
        assertEquals(
            0,
            ReducedMotionPolicy.durationMs(
                ReducedMotionPolicy.MotionKind.RESULT_ANIMATION,
                systemReducedMotion = true,
                userReduceMotion = false,
            ),
        )
        assertTrue(ReducedMotionPolicy.retainsStateFeedback(ReducedMotionPolicy.MotionKind.LOADING_TRANSITION))
        assertTrue(ReducedMotionPolicy.retainsStateFeedback(ReducedMotionPolicy.MotionKind.STATE_FEEDBACK))
    }

    @Test
    fun animatesWhenMotionAllowed() {
        assertTrue(
            ReducedMotionPolicy.shouldAnimate(
                ReducedMotionPolicy.MotionKind.LOADING_TRANSITION,
                systemReducedMotion = false,
                userReduceMotion = false,
            ),
        )
        assertTrue(
            ReducedMotionPolicy.durationMs(
                ReducedMotionPolicy.MotionKind.CANVAS_ZOOM,
                systemReducedMotion = false,
                userReduceMotion = false,
            ) > 0,
        )
    }
}
