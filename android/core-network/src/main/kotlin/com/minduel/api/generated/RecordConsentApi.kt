// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
package com.minduel.api.generated

public enum class ConsentRecordDecision { ACCEPT, WITHDRAW }
public enum class ConsentLanguage { en, ar }
public data class RecordConsentRequest(
    public val consentType: String,
    public val policyVersion: String,
    public val decision: ConsentRecordDecision,
    public val language: ConsentLanguage,
    public val evidenceContext: String,
)
public data class RecordConsentResponse(
    public val consentId: String,
    public val consentType: String,
    public val decision: ConsentRecordDecision,
    public val effectiveAt: String,
)

public interface RecordConsentApi {
    public suspend fun recordConsent(
        request: RecordConsentRequest,
        idempotencyKey: String,
        correlationId: String? = null,
    ): RecordConsentResponse
}
