package com.minduel.feature.safety

import java.text.Normalizer

enum class ReportReasonId {
    HARASSMENT,
    HATE_OR_DISCRIMINATION,
    SEXUAL_CONTENT,
    THREAT_OR_VIOLENCE,
    SELF_HARM_CONCERN,
    SPAM_OR_SCAM,
    IMPERSONATION,
    OTHER,
}

enum class ReportContext {
    ACTIVE_BATTLE,
    LEFT_BATTLE,
    TERMINATED_BATTLE,
    BATTLE_HISTORY,
}

/** A state-changing report command; the backend remains authoritative. */
data class SubmitReportCommand(
    val battleId: String,
    val clientCommandId: String,
    val reason: ReportReasonId,
    val context: ReportContext,
    val note: String?,
) {
    val normalisedNote: String? = note
        ?.trim()
        ?.takeIf(String::isNotEmpty)
        ?.let { Normalizer.normalize(it, Normalizer.Form.NFKC) }

    init {
        require(battleId.isNotBlank())
        require(clientCommandId.isNotBlank())
        require(normalisedNote == null || normalisedNote.length <= MAX_REPORT_NOTE_LENGTH)
        require(normalisedNote == null || normalisedNote.none(Char::isISOControl))
    }

    companion object {
        const val MAX_REPORT_NOTE_LENGTH = 1_000
    }
}

data class BlockParticipantCommand(
    val publicParticipantId: String,
    val clientCommandId: String,
) {
    init {
        require(publicParticipantId.isNotBlank())
        require(clientCommandId.isNotBlank())
    }
}

data class LeaveForSafetyCommand(
    val battleId: String,
    val clientCommandId: String,
) {
    init {
        require(battleId.isNotBlank())
        require(clientCommandId.isNotBlank())
    }
}

data class SafetyActionReceipt(
    val clientCommandId: String,
    val accepted: Boolean,
    val blockEffectiveImmediately: Boolean,
) {
    init {
        require(clientCommandId.isNotBlank())
        require(!blockEffectiveImmediately || accepted)
    }
}
