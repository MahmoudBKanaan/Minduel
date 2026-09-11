package com.minduel.core.designsystem.locale

import com.minduel.core.model.ContentLanguage

/**
 * Arabic plural categories (CLDR / ticket 2331) plus gender-neutral product wording helpers.
 *
 * Categories: zero, one, two, few (3–10), many (11–99), other.
 */
public enum class ArabicPluralCategory {
    ZERO,
    ONE,
    TWO,
    FEW,
    MANY,
    OTHER,
}

public object ArabicPluralisation {
    public fun category(count: Long): ArabicPluralCategory {
        require(count >= 0) { "count must be non-negative" }
        return when {
            count == 0L -> ArabicPluralCategory.ZERO
            count == 1L -> ArabicPluralCategory.ONE
            count == 2L -> ArabicPluralCategory.TWO
            count in 3L..10L -> ArabicPluralCategory.FEW
            count in 11L..99L -> ArabicPluralCategory.MANY
            else -> ArabicPluralCategory.OTHER
        }
    }

    public fun category(count: Int): ArabicPluralCategory = category(count.toLong())

    /**
     * Selects a plural form string for the content language.
     * English uses simple one/other; Arabic uses six categories.
     */
    public fun select(
        language: ContentLanguage,
        count: Int,
        enOne: String,
        enOther: String,
        arZero: String,
        arOne: String,
        arTwo: String,
        arFew: String,
        arMany: String,
        arOther: String,
    ): String {
        if (language == ContentLanguage.ENGLISH) {
            return if (count == 1) enOne else enOther
        }
        return when (category(count)) {
            ArabicPluralCategory.ZERO -> arZero
            ArabicPluralCategory.ONE -> arOne
            ArabicPluralCategory.TWO -> arTwo
            ArabicPluralCategory.FEW -> arFew
            ArabicPluralCategory.MANY -> arMany
            ArabicPluralCategory.OTHER -> arOther
        }
    }
}

/**
 * Gender-neutral product wording where linguistically feasible (ticket 2331).
 * Prefer collective / second-person neutral phrasing over masculine generics.
 */
public object GenderNeutralWording {
    public enum class Role {
        OPPONENT,
        PARTICIPANT,
        WINNER,
        SCORER,
    }

    /** Canonical neutral English labels. */
    public fun english(role: Role): String =
        when (role) {
            Role.OPPONENT -> "opponent"
            Role.PARTICIPANT -> "participant"
            Role.WINNER -> "winner"
            Role.SCORER -> "scorer"
        }

    /**
     * Neutral Arabic labels avoiding unnecessary masculine generics where product voice allows.
     * These are product glossary terms, not free translation.
     */
    public fun arabic(role: Role): String =
        when (role) {
            Role.OPPONENT -> "الخصم"
            Role.PARTICIPANT -> "المشارك/ـة"
            Role.WINNER -> "الفائز/ة"
            Role.SCORER -> "المُقيِّم/ـة"
        }

    public fun label(language: ContentLanguage, role: Role): String =
        if (language == ContentLanguage.ARABIC) arabic(role) else english(role)

    /** Prefer "you" / second person over gendered third person when addressing the user. */
    @Suppress("FunctionOnlyReturningConstant") // Public policy query; the constant true value is the enforced invariant.
    public fun secondPersonPreferred(): Boolean = true
}
