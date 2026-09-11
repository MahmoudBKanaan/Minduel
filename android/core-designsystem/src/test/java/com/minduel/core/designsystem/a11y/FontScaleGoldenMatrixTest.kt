package com.minduel.core.designsystem.a11y

import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ticket 2346 — screenshot/golden matrix at default, 1.3× and max font scale in LTR and RTL.
 *
 * Offline contract: validates matrix completeness and layout safety under each scale.
 * Device/golden pixel capture remains evidence under build/evidence/android-ui/font-scale/.
 */
class FontScaleGoldenMatrixTest {
    @Test
    fun matrixIncludesDefaultThirteenAndMaxInLtrAndRtl() {
        val cases = FontScaleGoldenMatrix.allCases()
        val scales = cases.map { it.fontScale }.toSet()
        assertTrue(scales.contains(1.0f))
        assertTrue(scales.contains(1.3f))
        assertTrue(scales.contains(2.0f))
        assertTrue(cases.any { it.language == ContentLanguage.ENGLISH && it.layoutLabel == "LTR" })
        assertTrue(cases.any { it.language == ContentLanguage.ARABIC && it.layoutLabel == "RTL" })
        // 8 screens × 3 scales × 2 directions
        assertEquals(48, cases.size)
    }

    @Test
    fun everyGoldenCaseIsLayoutSafeAtPhoneViewport() {
        FontScaleGoldenMatrix.allCases().forEach { case ->
            assertTrue(
                "unsafe layout for ${case.id}",
                FontScaleGoldenMatrix.assertLayoutSafe(case, viewportHeightDp = 720f),
            )
            assertTrue(case.evidencePath.contains(case.screen.id))
            assertTrue(case.evidencePath.contains(case.layoutLabel))
        }
    }
}
