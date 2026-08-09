package com.minduel.feature.assessment

public object AssessmentNavigation {
    public fun indexForNextOrder(
        orders: List<Int>,
        nextOrder: Int?,
        fallback: Int,
    ): Int {
        if (orders.isEmpty()) return 0
        val serverIndex = nextOrder?.let(orders::indexOf)?.takeIf { it >= 0 }
        return serverIndex ?: fallback.coerceIn(0, orders.lastIndex)
    }
}
