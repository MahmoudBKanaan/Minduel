package com.minduel.core.designsystem.locale

import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ticket 2331. */
class ArabicPluralisationTest {
    @Test
    fun arabicCategories() {
        assertEquals(ArabicPluralCategory.ZERO, ArabicPluralisation.category(0))
        assertEquals(ArabicPluralCategory.ONE, ArabicPluralisation.category(1))
        assertEquals(ArabicPluralCategory.TWO, ArabicPluralisation.category(2))
        assertEquals(ArabicPluralCategory.FEW, ArabicPluralisation.category(3))
        assertEquals(ArabicPluralCategory.FEW, ArabicPluralisation.category(10))
        assertEquals(ArabicPluralCategory.MANY, ArabicPluralisation.category(11))
        assertEquals(ArabicPluralCategory.MANY, ArabicPluralisation.category(99))
        assertEquals(ArabicPluralCategory.OTHER, ArabicPluralisation.category(100))
    }

    @Test
    fun selectUsesEnglishOneOtherAndArabicSixForms() {
        val en =
            ArabicPluralisation.select(
                ContentLanguage.ENGLISH,
                1,
                "one round",
                "many rounds",
                "z",
                "o",
                "t",
                "f",
                "m",
                "x",
            )
        assertEquals("one round", en)
        val arFew =
            ArabicPluralisation.select(
                ContentLanguage.ARABIC,
                5,
                "one round",
                "many rounds",
                "z",
                "o",
                "t",
                "few",
                "m",
                "x",
            )
        assertEquals("few", arFew)
    }

    @Test
    fun genderNeutralLabelsExist() {
        assertEquals("opponent", GenderNeutralWording.english(GenderNeutralWording.Role.OPPONENT))
        assertTrue(GenderNeutralWording.arabic(GenderNeutralWording.Role.PARTICIPANT).isNotBlank())
        assertTrue(GenderNeutralWording.secondPersonPreferred())
        assertEquals(
            "opponent",
            GenderNeutralWording.label(ContentLanguage.ENGLISH, GenderNeutralWording.Role.OPPONENT),
        )
    }
}
