package com.minduel.feature.privacy

enum class OptionalProcessingPurpose {
    MATCHING_USE,
    ANALYTICS,
    DIRECT_MARKETING,
}

data class ProcessingExplanation(
    val dataCategoryId: String,
    val purposeTextKey: String,
    val legalTreatmentTextKey: String,
    val retentionTextKey: String,
    val controlsTextKey: String,
) {
    init {
        require(dataCategoryId.isNotBlank())
        require(purposeTextKey.isNotBlank())
        require(legalTreatmentTextKey.isNotBlank())
        require(retentionTextKey.isNotBlank())
        require(controlsTextKey.isNotBlank())
    }
}

data class OptionalConsentState(
    val purpose: OptionalProcessingPurpose,
    val enabled: Boolean,
    val policyVersion: String,
) {
    init {
        require(policyVersion.isNotBlank())
    }
}

data class SetOptionalConsentCommand(
    val purpose: OptionalProcessingPurpose,
    val enabled: Boolean,
    val policyVersion: String,
    val clientCommandId: String,
) {
    init {
        require(policyVersion.isNotBlank())
        require(clientCommandId.isNotBlank())
    }
}

enum class RightsRequestStatus {
    REAUTHENTICATION_REQUIRED,
    QUEUED,
    IN_PROGRESS,
    COMPLETED,
    REJECTED,
}

enum class RightsRequestType {
    STRUCTURED_EXPORT,
    ACCOUNT_DELETION,
}

data class SubmitRightsRequestCommand(
    val type: RightsRequestType,
    val clientCommandId: String,
) {
    init {
        require(clientCommandId.isNotBlank())
    }
}

/** Server projection; the client cannot manufacture verification or completion. */
data class RightsRequestReceipt(
    val requestId: String,
    val type: RightsRequestType,
    val status: RightsRequestStatus,
    val submittedAtUtc: String,
    val statusMessageKey: String,
) {
    init {
        require(requestId.isNotBlank())
        require(submittedAtUtc.endsWith("Z"))
        require(statusMessageKey.isNotBlank())
    }
}

data class PrivacyDashboard(
    val explanations: List<ProcessingExplanation>,
    val optionalConsents: List<OptionalConsentState>,
    val activeRequests: List<RightsRequestReceipt>,
) {
    init {
        require(explanations.map { it.dataCategoryId }.distinct().size == explanations.size)
        require(optionalConsents.map { it.purpose }.distinct().size == optionalConsents.size)
        require(activeRequests.map { it.requestId }.distinct().size == activeRequests.size)
    }
}
