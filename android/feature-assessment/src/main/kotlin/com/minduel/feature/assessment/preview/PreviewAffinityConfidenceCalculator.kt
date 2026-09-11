package com.minduel.feature.assessment.preview

import java.math.BigDecimal

/**
 * Preview confidence calculator (KB §10.5). Blend:
 * 0.35×coverage + 0.30×consistency + 0.20×answeredRatio + 0.15×itemQuality, clamped [0,1].
 *
 * **Non-authoritative preview only** — never used for matching eligibility.
 */
class PreviewAffinityConfidenceCalculator {
    data class ConsistencyPair(
        val firstItemId: String,
        val secondItemId: String,
        val relation: String,
        val weight: BigDecimal,
    )

    data class Input(
        val orderedResponses: List<PreviewAffinityVectorCalculator.OrderedResponse>,
        val weightsByItemId: Map<String, List<PreviewAffinityVectorCalculator.ItemWeight>>,
        val qualityByItemId: Map<String, BigDecimal>,
        val consistencyPairs: List<ConsistencyPair> = emptyList(),
        val expectedItems: Int = 128,
    )

    data class PreviewConfidenceResult(
        val values: List<BigDecimal>,
        val answeredRatio: BigDecimal,
        val consistency: BigDecimal,
        val authoritative: Boolean = false,
        val label: String = PreviewVectorPrecision.NON_AUTHORITATIVE_LABEL,
    ) {
        init {
            require(values.size == DIMENSIONS)
            require(!authoritative) { "preview results must not claim authority" }
        }
    }

    @Suppress("CyclomaticComplexMethod", "LongMethod", "LoopWithTooManyJumpStatements")
    fun calculate(input: Input): PreviewConfidenceResult {
        require(input.expectedItems > 0)
        val mc = PreviewVectorPrecision.INTERMEDIATE
        val answered = input.orderedResponses.map { it.itemId }.toSet()
        val answerBy = input.orderedResponses.associate { it.itemId to it.answer }

        var answeredRatio =
            BigDecimal
                .valueOf(answered.size.toLong())
                .divide(BigDecimal.valueOf(input.expectedItems.toLong()), mc)
        if (answeredRatio > BigDecimal.ONE) answeredRatio = BigDecimal.ONE

        var contradictionWeight = BigDecimal.ZERO
        var pairWeightTotal = BigDecimal.ZERO
        for (pair in input.consistencyPairs) {
            val a = answerBy[pair.firstItemId] ?: continue
            val b = answerBy[pair.secondItemId] ?: continue
            pairWeightTotal = pairWeightTotal.add(pair.weight, mc)
            val same = a == b
            val contradiction =
                (pair.relation == "SAME" && !same) || (pair.relation == "OPPOSED" && same)
            if (contradiction) {
                contradictionWeight = contradictionWeight.add(pair.weight, mc)
            }
        }
        val rate =
            if (pairWeightTotal.signum() == 0) {
                BigDecimal.ZERO
            } else {
                contradictionWeight.divide(pairWeightTotal, mc)
            }
        var consistency = BigDecimal.ONE.subtract(rate, mc)
        if (consistency < BigDecimal.ZERO) consistency = BigDecimal.ZERO

        val values = ArrayList<BigDecimal>(DIMENSIONS)
        for (d in 1..DIMENSIONS) {
            var catalogueAbs = BigDecimal.ZERO
            var answeredAbs = BigDecimal.ZERO
            var qualityNumerator = BigDecimal.ZERO
            for ((itemId, rows) in input.weightsByItemId) {
                val w = rows.firstOrNull { it.dimensionId == d }?.weight ?: BigDecimal.ZERO
                val abs = w.abs()
                catalogueAbs = catalogueAbs.add(abs, mc)
                if (itemId in answered && abs.signum() != 0) {
                    answeredAbs = answeredAbs.add(abs, mc)
                    val q = input.qualityByItemId[itemId] ?: BigDecimal.ZERO
                    qualityNumerator = qualityNumerator.add(abs.multiply(q, mc), mc)
                }
            }
            if (catalogueAbs.signum() == 0) {
                values.add(PreviewVectorPrecision.zeroPersisted())
                continue
            }
            val coverage = answeredAbs.divide(catalogueAbs, mc)
            val itemQuality =
                if (answeredAbs.signum() == 0) {
                    BigDecimal.ZERO
                } else {
                    qualityNumerator.divide(answeredAbs, mc)
                }
            var conf =
                WEIGHT_COVERAGE
                    .multiply(coverage, mc)
                    .add(WEIGHT_CONSISTENCY.multiply(consistency, mc), mc)
                    .add(WEIGHT_ANSWERED_RATIO.multiply(answeredRatio, mc), mc)
                    .add(WEIGHT_ITEM_QUALITY.multiply(itemQuality, mc), mc)
            if (conf < BigDecimal.ZERO) conf = BigDecimal.ZERO
            if (conf > BigDecimal.ONE) conf = BigDecimal.ONE
            values.add(PreviewVectorPrecision.toPersisted(conf))
        }

        return PreviewConfidenceResult(
            values = values,
            answeredRatio = PreviewVectorPrecision.toPersisted(answeredRatio),
            consistency = PreviewVectorPrecision.toPersisted(consistency),
        )
    }

    companion object {
        const val DIMENSIONS: Int = 32
        val WEIGHT_COVERAGE: BigDecimal = BigDecimal("0.35")
        val WEIGHT_CONSISTENCY: BigDecimal = BigDecimal("0.30")
        val WEIGHT_ANSWERED_RATIO: BigDecimal = BigDecimal("0.20")
        val WEIGHT_ITEM_QUALITY: BigDecimal = BigDecimal("0.15")
    }
}
