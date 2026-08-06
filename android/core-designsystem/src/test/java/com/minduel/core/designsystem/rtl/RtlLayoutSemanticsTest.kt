package com.minduel.core.designsystem.rtl

import androidx.compose.ui.unit.LayoutDirection
import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2332. */
class RtlLayoutSemanticsTest {
    @Test
    fun arabicIsRtlEnglishIsLtr() {
        assertEquals(LayoutDirection.Rtl, RtlLayoutSemantics.layoutDirection(ContentLanguage.ARABIC))
        assertEquals(LayoutDirection.Ltr, RtlLayoutSemantics.layoutDirection(ContentLanguage.ENGLISH))
    }

    @Test
    fun mirrorsNavigationIconsButNotMediaTimeline() {
        assertTrue(
            RtlLayoutSemantics.mirrorDirectionalIcon(ContentLanguage.ARABIC, DirectionalIconKind.BACK),
        )
        assertTrue(
            RtlLayoutSemantics.mirrorDirectionalIcon(ContentLanguage.ARABIC, DirectionalIconKind.CHEVRON_NEXT),
        )
        assertFalse(
            RtlLayoutSemantics.mirrorDirectionalIcon(ContentLanguage.ARABIC, DirectionalIconKind.MEDIA_PLAY),
        )
        assertFalse(
            RtlLayoutSemantics.mirrorDirectionalIcon(
                ContentLanguage.ARABIC,
                DirectionalIconKind.TIMELINE_PLAYHEAD,
            ),
        )
        assertFalse(
            RtlLayoutSemantics.mirrorDirectionalIcon(ContentLanguage.ENGLISH, DirectionalIconKind.BACK),
        )
    }

    @Test
    fun scoreAndTimelineStayLogical() {
        assertEquals(LogicalLane.PRIMARY, RtlLayoutSemantics.scoreLane(own = true))
        assertEquals(LogicalLane.SECONDARY, RtlLayoutSemantics.scoreLane(own = false))
        assertEquals(TimelineSemantics.LOGICAL_SEQUENCE, RtlLayoutSemantics.timelineProgression())
    }
}
