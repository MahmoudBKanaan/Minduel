package com.minduel.app.architecture

import java.util.UUID

/** Local metadata is only a bounded hint; the server snapshot remains authoritative. */
internal object ProcessRecoveryPolicy {
    private const val MAX_RECOVERY_AGE_MILLIS = 24L * 60L * 60L * 1_000L

    fun accepts(candidate: LocalBattleRecovery, nowEpochMillis: Long): Boolean =
        runCatching { UUID.fromString(candidate.battleId) }.isSuccess &&
            candidate.lastAcknowledgedSequence >= 0 &&
            candidate.updatedAtEpochMillis in (nowEpochMillis - MAX_RECOVERY_AGE_MILLIS)..nowEpochMillis
}
