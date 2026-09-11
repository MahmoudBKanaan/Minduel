package com.minduel.feature.assessment.preview

import java.math.BigDecimal

/**
 * Preview Affinity Vector calculator (KB §10.4). For dimension k over answered items:
 * numerator = Σ(w×s), denominator = Σ|w|, raw = num/den, clamp [-1,1]; 0 if den == 0.
 *
 * Output is always labelled [NON_AUTHORITATIVE_PREVIEW]. Production matching uses the backend only.
 */
class PreviewAffinityVectorCalculator {
    data class ItemWeight(
        val itemId: String,
        val dimensionId: Int,
        val weight: BigDecimal,
    )

    data class OrderedResponse(
        val itemId: String,
        val ordinal: Int,
        val answer: Short,
    )

    data class Input(
        val assessmentVersionId: String,
        val orderedResponses: List<OrderedResponse>,
        val weightsByItemId: Map<String, List<ItemWeight>>,
    )

    data class PreviewVectorResult(
        val values: List<BigDecimal>,
        val authoritative: Boolean = false,
        val label: String = PreviewVectorPrecision.NON_AUTHORITATIVE_LABEL,
    ) {
        init {
            require(values.size == DIMENSIONS)
            require(!authoritative) { "preview results must not claim authority" }
        }
    }

    fun calculate(input: Input): PreviewVectorResult {
        val values = (1..DIMENSIONS).map { d -> calculateDimension(input, d) }
        return PreviewVectorResult(values = values)
    }

    fun calculateDimension(
        input: Input,
        dimensionId: Int,
    ): BigDecimal {
        require(dimensionId in 1..DIMENSIONS)
        val mc = PreviewVectorPrecision.INTERMEDIATE
        var numerator = BigDecimal.ZERO
        var denominator = BigDecimal.ZERO
        for (response in input.orderedResponses) {
            val weight = weightFor(input, response.itemId, dimensionId)
            if (weight.signum() == 0) continue
            val s = BigDecimal.valueOf(response.answer.toLong())
            numerator = numerator.add(weight.multiply(s, mc), mc)
            denominator = denominator.add(weight.abs(), mc)
        }
        if (denominator.signum() == 0) {
            return PreviewVectorPrecision.zeroPersisted()
        }
        var raw = numerator.divide(denominator, mc)
        if (raw > BigDecimal.ONE) raw = BigDecimal.ONE
        if (raw < BigDecimal.ONE.negate()) raw = BigDecimal.ONE.negate()
        return PreviewVectorPrecision.toPersisted(raw)
    }

    private fun weightFor(
        input: Input,
        itemId: String,
        dimensionId: Int,
    ): BigDecimal {
        val rows = input.weightsByItemId[itemId].orEmpty()
        for (row in rows) {
            if (row.dimensionId == dimensionId) return row.weight
        }
        return BigDecimal.ZERO
    }

    companion object {
        const val DIMENSIONS: Int = 32
    }
}
