package com.minduel.feature.assessment.preview

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * Preview-only precision rules mirrored from backend
 * `docs/architecture/vector-precision.md`. Intermediate math uses DECIMAL64;
 * persisted components use scale 6 with HALF_EVEN.
 *
 * **Non-authoritative:** Android preview calculators must never be treated as
 * the production server result for matching or legal decisions.
 */
object PreviewVectorPrecision {
    val INTERMEDIATE: MathContext = MathContext.DECIMAL64
    const val PERSISTED_SCALE: Int = 6
    val PERSISTED_ROUNDING: RoundingMode = RoundingMode.HALF_EVEN

    const val NON_AUTHORITATIVE_LABEL: String =
        "NON_AUTHORITATIVE_PREVIEW — client-side only; backend remains source of truth"

    fun toPersisted(value: BigDecimal): BigDecimal =
        value.setScale(PERSISTED_SCALE, PERSISTED_ROUNDING)

    fun zeroPersisted(): BigDecimal = BigDecimal.ZERO.setScale(PERSISTED_SCALE, PERSISTED_ROUNDING)

    fun onePersisted(): BigDecimal = BigDecimal.ONE.setScale(PERSISTED_SCALE, PERSISTED_ROUNDING)
}
